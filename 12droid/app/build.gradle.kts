plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "team.jusu.twelvedroid"
    compileSdk = 35

    defaultConfig {
        applicationId = "team.jusu.twelvedroid"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        ndk { abiFilters += "arm64-v8a" }
        externalNativeBuild {
            cmake {
                arguments += "-DPYTHON_PREFIX_DIR=${layout.projectDirectory.dir("../third_party/cpython/prefix").asFile.absolutePath}"
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true }
    ndkVersion = "27.2.12479018"
    externalNativeBuild {
        cmake {
            path = file("src/main/c/CMakeLists.txt")
            version = "3.22.1"
        }
    }
    packaging { resources.excludes += "/META-INF/{AL2.0,LGPL2.1}" }
}


val pythonPrefix = layout.projectDirectory.dir("../third_party/cpython/prefix").asFile
val generatedPythonAssets = layout.buildDirectory.dir("generated/pythonAssets")
val generatedPythonJniLibs = layout.buildDirectory.dir("generated/pythonJniLibs")

if (!File(pythonPrefix, "include/python3.14/Python.h").isFile ||
    !File(pythonPrefix, "lib/libpython3.14.so").isFile) {
    throw GradleException(
        "The verified CPython Android prefix is missing. Run: ../scripts/bootstrap-cpython.sh"
    )
}

android.sourceSets.getByName("main").assets.srcDir(generatedPythonAssets)
android.sourceSets.getByName("main").jniLibs.srcDir(generatedPythonJniLibs)

val preparePythonAssets = tasks.register<org.gradle.api.tasks.Sync>("preparePythonAssets") {
    from(File(pythonPrefix, "lib/python3.14")) {
        exclude("**/__pycache__/**")
        eachFile {
            if (name.endsWith(".gz") || name.endsWith("-")) name = "$name-"
        }
    }
    into(generatedPythonAssets.map { it.dir("python/lib/python3.14") })
}

val preparePythonLicense = tasks.register<org.gradle.api.tasks.Copy>("preparePythonLicense") {
    from(layout.projectDirectory.file("../third_party/licenses/CPython-PSF-LICENSE.txt"))
    into(generatedPythonAssets.map { it.dir("licenses") })
}

val preparePythonJniLibs = tasks.register<org.gradle.api.tasks.Sync>("preparePythonJniLibs") {
    from(File(pythonPrefix, "lib")) {
        include("*.so")
    }
    into(generatedPythonJniLibs.map { it.dir("arm64-v8a") })
}

tasks.named("preBuild").configure {
    dependsOn(preparePythonAssets, preparePythonJniLibs, preparePythonLicense)
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.09.03"))
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.documentfile:documentfile:1.0.1")
    implementation("com.termux.termux-app:terminal-view:0.118.0")
    implementation("com.termux.termux-app:terminal-emulator:0.118.0")
    implementation("org.bouncycastle:bcprov-jdk18on:1.80")
    debugImplementation("androidx.compose.ui:ui-tooling")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14.1")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test:core:1.6.1")
}

// Robolectric downloads its Android framework JAR at test runtime rather than
// through Gradle's normal dependency resolver. Use Maven Central's canonical
// hostname explicitly so this fetch does not depend on repo1.maven.org routing.
tasks.withType<org.gradle.api.tasks.testing.Test>().configureEach {
    systemProperty("robolectric.dependency.repo.url", "https://repo.maven.apache.org/maven2")
}
