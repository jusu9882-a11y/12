cmake_minimum_required(VERSION 3.22.1)
project(twelvedroid_python C)

if(NOT DEFINED PYTHON_PREFIX_DIR)
    message(FATAL_ERROR "PYTHON_PREFIX_DIR is required. Run ../scripts/bootstrap-cpython.sh first.")
endif()

set(PYTHON_VERSION "3.14")
set(PYTHON_INCLUDE_DIR "${PYTHON_PREFIX_DIR}/include/python${PYTHON_VERSION}")
set(PYTHON_LIBRARY "${PYTHON_PREFIX_DIR}/lib/libpython${PYTHON_VERSION}.so")

if(NOT EXISTS "${PYTHON_INCLUDE_DIR}/Python.h" OR NOT EXISTS "${PYTHON_LIBRARY}")
    message(FATAL_ERROR "CPython Android prefix is incomplete: ${PYTHON_PREFIX_DIR}")
endif()

add_library(python314 SHARED IMPORTED)
set_target_properties(python314 PROPERTIES IMPORTED_LOCATION "${PYTHON_LIBRARY}")

add_library(python_bridge SHARED python_bridge.c)
target_include_directories(python_bridge PRIVATE "${PYTHON_INCLUDE_DIR}")
target_compile_options(python_bridge PRIVATE -Wall -Wextra -Werror=return-type)
target_link_libraries(python_bridge PRIVATE python314 log)
