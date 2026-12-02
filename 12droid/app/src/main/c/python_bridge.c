#include <jni.h>
#include <Python.h>
#include <android/log.h>
#include <errno.h>
#include <fcntl.h>
#include <limits.h>
#include <pthread.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <unistd.h>

#define LOG_TAG "12DroidPython"

static pthread_mutex_t runtime_mutex = PTHREAD_MUTEX_INITIALIZER;
static int runtime_started = 0;

static const char *CONSOLE_BOOTSTRAP =
    "import code, io, sys\n"
    "_12droid_console = code.InteractiveConsole()\n"
    "def _12droid_push(source):\n"
    "    stdout = io.StringIO()\n"
    "    stderr = io.StringIO()\n"
    "    old_stdout, old_stderr = sys.stdout, sys.stderr\n"
    "    try:\n"
    "        sys.stdout, sys.stderr = stdout, stderr\n"
    "        more = _12droid_console.push(source)\n"
    "    finally:\n"
    "        sys.stdout, sys.stderr = old_stdout, old_stderr\n"
    "    return (stdout.getvalue(), stderr.getvalue(), bool(more))\n";

static void throw_python_error(JNIEnv *env, const char *message) {
    jclass exception = (*env)->FindClass(env, "java/lang/IllegalStateException");
    if (exception != NULL) {
        (*env)->ThrowNew(env, exception, message);
    }
}

static jstring new_utf8(JNIEnv *env, const char *value) {
    return (*env)->NewStringUTF(env, value != NULL ? value : "");
}

JNIEXPORT void JNICALL
Java_team_jusu_twelvedroid_PythonRuntime_nativeStart(
    JNIEnv *env, jobject instance, jstring home_value, jstring temp_value
) {
    (void)instance;
    pthread_mutex_lock(&runtime_mutex);
    if (runtime_started) {
        pthread_mutex_unlock(&runtime_mutex);
        return;
    }
    if (Py_IsInitialized()) {
        pthread_mutex_unlock(&runtime_mutex);
        throw_python_error(env, "Python initialization previously failed; restart 12Droid before trying again.");
        return;
    }

    const char *home_utf8 = (*env)->GetStringUTFChars(env, home_value, NULL);
    const char *temp_utf8 = (*env)->GetStringUTFChars(env, temp_value, NULL);
    if (home_utf8 == NULL || temp_utf8 == NULL) {
        if (home_utf8 != NULL) (*env)->ReleaseStringUTFChars(env, home_value, home_utf8);
        if (temp_utf8 != NULL) (*env)->ReleaseStringUTFChars(env, temp_value, temp_utf8);
        pthread_mutex_unlock(&runtime_mutex);
        throw_python_error(env, "Could not read the Python runtime paths.");
        return;
    }

    if (setenv("TMPDIR", temp_utf8, 1) != 0) {
        (*env)->ReleaseStringUTFChars(env, home_value, home_utf8);
        (*env)->ReleaseStringUTFChars(env, temp_value, temp_utf8);
        pthread_mutex_unlock(&runtime_mutex);
        throw_python_error(env, "Could not configure Python's temporary directory.");
        return;
    }

    PyConfig config;
    PyConfig_InitPythonConfig(&config);
    config.parse_argv = 0;
    config.install_signal_handlers = 0;
    char *python_argv[] = {""};
    PyStatus status = PyConfig_SetBytesArgv(&config, 1, python_argv);
    wchar_t *home_wide = Py_DecodeLocale(home_utf8, NULL);
    if (home_wide == NULL) {
        PyConfig_Clear(&config);
        (*env)->ReleaseStringUTFChars(env, home_value, home_utf8);
        (*env)->ReleaseStringUTFChars(env, temp_value, temp_utf8);
        pthread_mutex_unlock(&runtime_mutex);
        throw_python_error(env, "Could not decode the Python runtime path.");
        return;
    }

    if (!PyStatus_Exception(status)) {
        status = PyConfig_SetString(&config, &config.home, home_wide);
    }
    PyMem_RawFree(home_wide);
    if (!PyStatus_Exception(status)) {
        status = Py_InitializeFromConfig(&config);
    }
    PyConfig_Clear(&config);

    (*env)->ReleaseStringUTFChars(env, home_value, home_utf8);
    (*env)->ReleaseStringUTFChars(env, temp_value, temp_utf8);

    if (PyStatus_Exception(status)) {
        const char *detail = status.err_msg != NULL ? status.err_msg : "Unknown CPython initialization error.";
        char message[1024];
        snprintf(message, sizeof(message), "Could not initialize embedded Python: %s", detail);
        pthread_mutex_unlock(&runtime_mutex);
        throw_python_error(env, message);
        return;
    }

    if (PyRun_SimpleString(CONSOLE_BOOTSTRAP) != 0) {
        PyErr_Print();
        PyEval_SaveThread();
        pthread_mutex_unlock(&runtime_mutex);
        throw_python_error(env, "Could not initialize the persistent Python console.");
        return;
    }

    runtime_started = 1;
    PyEval_SaveThread();
    pthread_mutex_unlock(&runtime_mutex);
    __android_log_print(ANDROID_LOG_INFO, LOG_TAG, "Embedded CPython initialized.");
}

JNIEXPORT jobjectArray JNICALL
Java_team_jusu_twelvedroid_PythonRuntime_nativeExecute(
    JNIEnv *env, jobject instance, jstring source_value, jstring working_directory_value
) {
    (void)instance;
    if (!runtime_started || !Py_IsInitialized()) {
        throw_python_error(env, "Python is not initialized. Run '12forge install python' first.");
        return NULL;
    }

    const char *source = (*env)->GetStringUTFChars(env, source_value, NULL);
    const char *working_directory = (*env)->GetStringUTFChars(env, working_directory_value, NULL);
    if (source == NULL || working_directory == NULL) {
        if (source != NULL) (*env)->ReleaseStringUTFChars(env, source_value, source);
        if (working_directory != NULL) (*env)->ReleaseStringUTFChars(env, working_directory_value, working_directory);
        return NULL;
    }

    PyGILState_STATE gil = PyGILState_Ensure();
    int original_cwd_fd = open(".", O_RDONLY | O_CLOEXEC);
    if (original_cwd_fd < 0 || chdir(working_directory) != 0) {
        char message[1024];
        snprintf(message, sizeof(message), "Could not enter Python working directory %s: %s",
                 working_directory, strerror(errno));
        if (original_cwd_fd >= 0) close(original_cwd_fd);
        PyGILState_Release(gil);
        (*env)->ReleaseStringUTFChars(env, source_value, source);
        (*env)->ReleaseStringUTFChars(env, working_directory_value, working_directory);
        throw_python_error(env, message);
        return NULL;
    }
    PyObject *main_module = PyImport_AddModule("__main__");
    PyObject *globals = main_module != NULL ? PyModule_GetDict(main_module) : NULL;
    PyObject *push = globals != NULL ? PyDict_GetItemString(globals, "_12droid_push") : NULL;
    PyObject *argument = PyUnicode_FromString(source);
    PyObject *result = (push != NULL && argument != NULL)
        ? PyObject_CallOneArg(push, argument)
        : NULL;

    jobjectArray output = NULL;
    if (result == NULL || !PyTuple_Check(result) || PyTuple_Size(result) != 3) {
        PyErr_Print();
        throw_python_error(env, "Python execution failed inside the embedded interpreter.");
    } else {
        PyObject *stdout_value = PyTuple_GetItem(result, 0);
        PyObject *stderr_value = PyTuple_GetItem(result, 1);
        PyObject *more_value = PyTuple_GetItem(result, 2);
        const char *stdout_utf8 = PyUnicode_AsUTF8(stdout_value);
        const char *stderr_utf8 = PyUnicode_AsUTF8(stderr_value);
        int more = PyObject_IsTrue(more_value);

        jclass string_class = (*env)->FindClass(env, "java/lang/String");
        output = (*env)->NewObjectArray(env, 3, string_class, NULL);
        if (output != NULL) {
            (*env)->SetObjectArrayElement(env, output, 0, new_utf8(env, stdout_utf8));
            (*env)->SetObjectArrayElement(env, output, 1, new_utf8(env, stderr_utf8));
            (*env)->SetObjectArrayElement(env, output, 2, new_utf8(env, more ? "1" : "0"));
        }
        if (stdout_utf8 == NULL || stderr_utf8 == NULL || more < 0) {
            PyErr_Print();
            throw_python_error(env, "Could not read Python console output.");
        }
    }

    Py_XDECREF(result);
    Py_XDECREF(argument);
    if (fchdir(original_cwd_fd) != 0) {
        __android_log_print(ANDROID_LOG_ERROR, LOG_TAG,
                            "Could not restore app working directory: %s", strerror(errno));
    }
    close(original_cwd_fd);
    PyGILState_Release(gil);
    (*env)->ReleaseStringUTFChars(env, source_value, source);
    (*env)->ReleaseStringUTFChars(env, working_directory_value, working_directory);
    return output;
}

JNIEXPORT jstring JNICALL
Java_team_jusu_twelvedroid_PythonRuntime_nativeVersion(
    JNIEnv *env, jobject instance
) {
    (void)instance;
    if (!runtime_started || !Py_IsInitialized()) {
        return new_utf8(env, "Python runtime is not installed.");
    }
    PyGILState_STATE gil = PyGILState_Ensure();
    const char *version = Py_GetVersion();
    jstring result = new_utf8(env, version);
    PyGILState_Release(gil);
    return result;
}
