cmake_minimum_required(VERSION 3.22)
project(notewave_whisper C CXX)

set(CMAKE_CXX_STANDARD 17)

# whisper.cpp 1.9.6 源码位置：优先使用仓库内置 third_party/whisper.cpp（自包含构建）；
# 兼容本地开发时与工程同级的 whisper.cpp 目录。
set(_WHISPER_CANDIDATES
    "${CMAKE_CURRENT_SOURCE_DIR}/../../../../third_party/whisper.cpp"
    "${CMAKE_CURRENT_SOURCE_DIR}/../../../../../whisper.cpp"
)
set(WHISPER_DIR "")
foreach(_candidate IN LISTS _WHISPER_CANDIDATES)
    if(EXISTS "${_candidate}/src/whisper.cpp")
        set(WHISPER_DIR "${_candidate}")
        break()
    endif()
endforeach()
if(WHISPER_DIR STREQUAL "")
    set(WHISPER_DIR "${CMAKE_CURRENT_SOURCE_DIR}/../../../../third_party/whisper.cpp")
endif()
message(STATUS "NoteWave: WHISPER_DIR=${WHISPER_DIR}")

if(NOT EXISTS "${WHISPER_DIR}/src/whisper.cpp")
    message(FATAL_ERROR "whisper.cpp sources not found at ${WHISPER_DIR}/src/whisper.cpp")
endif()

set(GGML_OPENMP OFF CACHE BOOL "" FORCE)
set(GGML_CCACHE OFF CACHE BOOL "" FORCE)
set(GGML_BUILD_TESTS OFF CACHE BOOL "" FORCE)
set(GGML_BUILD_EXAMPLES OFF CACHE BOOL "" FORCE)

add_library(notewave_whisper SHARED
    whisper_jni.c
    ${WHISPER_DIR}/src/whisper.cpp
    ${WHISPER_DIR}/src/aneforge/whisper-aneforge.cpp
)

target_include_directories(notewave_whisper PRIVATE
    ${WHISPER_DIR}
    ${WHISPER_DIR}/include
    ${WHISPER_DIR}/src
    ${WHISPER_DIR}/ggml/include
    ${WHISPER_DIR}/ggml/src
    ${WHISPER_DIR}/ggml/src/ggml-cpu
)

target_compile_definitions(notewave_whisper PRIVATE GGML_USE_CPU)

# whisper_version() returns WHISPER_VERSION (same as the official Android example does)
file(READ "${WHISPER_DIR}/CMakeLists.txt" _MAIN_CMAKE_CONTENT)
string(REGEX MATCH "set\\(WHISPER_VERSION_MAJOR ([0-9]+)\\)" _VM "${_MAIN_CMAKE_CONTENT}")
set(_V_MAJOR ${CMAKE_MATCH_1})
string(REGEX MATCH "set\\(WHISPER_VERSION_MINOR ([0-9]+)\\)" _VM "${_MAIN_CMAKE_CONTENT}")
set(_V_MINOR ${CMAKE_MATCH_1})
string(REGEX MATCH "set\\(WHISPER_VERSION_PATCH ([0-9]+)\\)" _VM "${_MAIN_CMAKE_CONTENT}")
set(_V_PATCH ${CMAKE_MATCH_1})
set(WHISPER_VERSION "${_V_MAJOR}.${_V_MINOR}.${_V_PATCH}")
message(STATUS "NoteWave: whisper.cpp version=${WHISPER_VERSION}")
target_compile_definitions(notewave_whisper PRIVATE WHISPER_VERSION="${WHISPER_VERSION}")

target_compile_options(notewave_whisper PRIVATE
    -O3
    -fvisibility=hidden
    -ffunction-sections
    -fdata-sections
)

if(ANDROID_ABI STREQUAL "arm64-v8a")
    target_compile_options(notewave_whisper PRIVATE -march=armv8.2-a+fp16)
endif()

add_subdirectory(${WHISPER_DIR}/ggml ${CMAKE_CURRENT_BINARY_DIR}/ggml EXCLUDE_FROM_ALL)

find_library(LOG_LIB log)
target_link_libraries(notewave_whisper PRIVATE ggml ${LOG_LIB} android)
