# Earthworm Jim HD, Android build on ReXGlue v0.10.0 (upstream + android/sdk-patches). Not used by the desktop
# build (ewj/CMakeLists.txt, v0.12). Structure follows Rayman Origins' rex/CMakeLists.txt, which runs on phones.
#
# Inputs from CI (see .github/workflows/android.yml):
#   -Drexglue_DIR=<sdk prefix>/lib/cmake/rexglue   -DCMAKE_FIND_ROOT_PATH=<sdk prefix>
#   -DREXGLUE_HOST_TOOL=<host rexglue 0.10.0>      codegen runs on the build machine, not on the phone
cmake_minimum_required(VERSION 3.25)
project(earthworm_jim_hd LANGUAGES C CXX)

set(CMAKE_CXX_STANDARD 23)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

if(NOT ANDROID)
    message(FATAL_ERROR "ewj/android_v010 is the Android build only. The desktop build is ewj/CMakeLists.txt.")
endif()

# Codegen output: generated/v010/default (manifest out_directory_path); the SDK's cmake glue sits one level up.
# The codegen writes rexglue.cmake either under generated/v010 or directly under generated (CI log, 2026-12-06).
if(EXISTS ${CMAKE_CURRENT_SOURCE_DIR}/../generated/v010/rexglue.cmake)
    include(${CMAKE_CURRENT_SOURCE_DIR}/../generated/v010/rexglue.cmake)
else()
    include(${CMAKE_CURRENT_SOURCE_DIR}/../generated/rexglue.cmake)
endif()

set(EWJ_V010_SOURCES
    main_android_v010.cpp
    android_v010_glue.cpp
    abi_helpers_v010.cpp
    ../src/profile_fix.cpp
)

# The cross build's rexglue target is the Android binary; codegen needs the host one (as in Rayman).
set(REXGLUE_HOST_TOOL "" CACHE FILEPATH "Host rexglue binary for codegen when cross-compiling")
if(REXGLUE_HOST_TOOL)
    set_target_properties(rex::rexglue PROPERTIES
        IMPORTED_LOCATION_RELEASE "${REXGLUE_HOST_TOOL}"
        IMPORTED_LOCATION "${REXGLUE_HOST_TOOL}")
endif()

# Translated code: CI runs the codegen (and caches it) before CMake, into ewj/generated/v010/default.
# rexglue_setup_target() is NOT used: its codegen rule expects the manifest and the stamp next to this
# CMakeLists (android_v010/), so every build re-ran the translation and failed (CI run, 2026-12-07).
# The compile part of the macro is repeated here without that rule.
set(EWJ_V010_GEN_DIR "${CMAKE_CURRENT_SOURCE_DIR}/../generated/v010/default")
if(NOT REXGLUE_ENTRYPOINT_GENERATED_SOURCES AND EXISTS "${EWJ_V010_GEN_DIR}/sources.cmake")
    include("${EWJ_V010_GEN_DIR}/sources.cmake")
    set(REXGLUE_ENTRYPOINT_GENERATED_SOURCES ${GENERATED_SOURCES})
endif()
if(NOT REXGLUE_ENTRYPOINT_GENERATED_SOURCES)
    message(FATAL_ERROR "No generated sources for v0.10 in ${EWJ_V010_GEN_DIR}: run the codegen (CI step 'Translate the game') first.")
endif()
set(REXGLUE_ENTRYPOINT_INCLUDE_DIR "${EWJ_V010_GEN_DIR}")

add_library(earthworm_jim_hd_recomp OBJECT ${REXGLUE_ENTRYPOINT_GENERATED_SOURCES})
target_include_directories(earthworm_jim_hd_recomp PRIVATE
    ${CMAKE_CURRENT_SOURCE_DIR}/..
    ${CMAKE_CURRENT_SOURCE_DIR}/../src
    ${REXGLUE_ENTRYPOINT_INCLUDE_DIR})
target_link_libraries(earthworm_jim_hd_recomp PRIVATE rex::runtime)
rexglue_apply_target_settings(earthworm_jim_hd_recomp)
rexglue_apply_recomp_settings(earthworm_jim_hd_recomp
    "${REXGLUE_ENTRYPOINT_INCLUDE_DIR}/earthworm_jim_hd_pch.h")

# SDLActivity loads libmain.so and calls SDL_main in it (rexglue_configure_target adds the SDK's SDL entry point).
add_library(earthworm_jim_hd SHARED ${EWJ_V010_SOURCES})
set_target_properties(earthworm_jim_hd PROPERTIES OUTPUT_NAME main)
target_compile_definitions(earthworm_jim_hd PRIVATE EWJ_REX_V010=1)
target_include_directories(earthworm_jim_hd PRIVATE
    ${CMAKE_CURRENT_SOURCE_DIR}/..
    ${REXGLUE_ENTRYPOINT_INCLUDE_DIR})
target_link_libraries(earthworm_jim_hd PRIVATE earthworm_jim_hd_recomp rex::runtime)
rexglue_configure_target(earthworm_jim_hd GPU_PLUGINS xenos)

target_link_libraries(earthworm_jim_hd PRIVATE log android)
