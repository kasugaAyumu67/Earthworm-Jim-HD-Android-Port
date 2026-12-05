# Earthworm Jim HD: the game, recompiled from the Xbox Live Arcade executable by
# the ReXGlue SDK v0.12. The launcher is a separate project (../launcher) that
# installs the player's files and starts this program.
#
# Android: the same translated code is built as libmain.so, which SDLActivity loads
# (the SDK's SDL_main runs the game). See docs/ANDROID-PORT.md.

cmake_minimum_required(VERSION 3.25)
project(earthworm_jim_hd VERSION 2.0.0 LANGUAGES CXX)

set(CMAKE_CXX_STANDARD 23)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

# Diagnosis build (Android only, workflow android-hwasan.yml): HWAddressSanitizer instruments the game's code
# so a bad heap write stops at the write, with its stack, instead of crashing later in an allocator (the
# release crash of CI run 2026-12-05: a corrupt pointer freed in CLIArgList::Parse). Off for the release.
option(EWJ_ANDROID_HWASAN "Build the Android game with HWAddressSanitizer (diagnosis only)" OFF)
if(ANDROID AND EWJ_ANDROID_HWASAN)
  add_compile_options(-fsanitize=hwaddress -fno-omit-frame-pointer -g1)
  add_link_options(-fsanitize=hwaddress)
  message(STATUS "EWJ: HWAddressSanitizer on (diagnosis build)")
endif()

# The Android SDK is built by the workflow into REXGLUE_ANDROID_DIR (its install prefix).
# A cross toolchain may limit find_package to its own root path, and then CMAKE_PREFIX_PATH does not reach
# the prefix (CI run 14 failed this way). The prefix is therefore also a root path, so every package under it
# (rexglue, and the SDL3 that rexglueConfig.cmake pulls in with find_dependency, CI run 15) is found. The
# rexglue directory is also given directly, as an explicit location.
if(ANDROID AND REXGLUE_ANDROID_DIR)
  list(PREPEND CMAKE_PREFIX_PATH "${REXGLUE_ANDROID_DIR}")
  list(APPEND CMAKE_FIND_ROOT_PATH "${REXGLUE_ANDROID_DIR}")
  set(rexglue_DIR "${REXGLUE_ANDROID_DIR}/lib/cmake/rexglue")
endif()
find_package(rexglue 0.12.0 REQUIRED CONFIG)
# Cross build: rex::rexglue is the TARGET binary (bin/rexglue for Android), and rexglue_project runs it as the
# codegen step. That binary cannot run on the build host (CI run 17: "Exec format error"), so codegen uses the
# host tool passed by the workflow (the same release, 0.12.0). The imported target's location is replaced
# before rexglue_project reads it.
if(REXGLUE_HOST_CODEGEN)
  foreach(_cfg IN ITEMS RELEASE RELWITHDEBINFO DEBUG)
    set_target_properties(rex::rexglue PROPERTIES IMPORTED_LOCATION_${_cfg} "${REXGLUE_HOST_CODEGEN}")
  endforeach()
  set_target_properties(rex::rexglue PROPERTIES IMPORTED_LOCATION "${REXGLUE_HOST_CODEGEN}")
endif()
# Android: the generated game code is compiled at this optimization level (SDK option REXGLUE_RECOMP_OPTIMIZATION).
# At -O2 the CI runner did not finish the last generated units in 28 minutes (CI run 19, canceled). -O1 compiles
# much faster and the game runs slower. Set EWJ_ANDROID_RECOMP_OPTIMIZATION to O2 to go back to the SDK default.
# O0 by default while the build is being brought up: at O1 the CI runner never finished the last generated units
# (CI logs of 2026-12-04: 257 of 260 objects, then nothing for 57 minutes). O0 compiles in minutes. The game runs
# slower; once the APK builds, move back to O1 per file for the units that compile fast enough.
set(EWJ_ANDROID_RECOMP_OPTIMIZATION O0 CACHE STRING "Optimization of the generated game code on Android (O0-O3)")
if(ANDROID)
  set(REXGLUE_RECOMP_OPTIMIZATION "${EWJ_ANDROID_RECOMP_OPTIMIZATION}")
endif()
rexglue_project(earthworm_jim_hd OUTPUT_DIR generated/default)

# Android: earthworm_jim_hd_register.cpp did not finish in the CI runner in 57 minutes at -O1 (CI log, run of 2026-12-04:
# 257 of 260 objects done, and register.cpp never reported). It registers the game's functions and tables, so -O0 costs
# almost nothing at run time, and the compile takes minutes instead of over an hour. COMPILE_OPTIONS come after the
# target's -O1, so this -O0 is the one clang uses.
if(ANDROID AND EXISTS "${CMAKE_CURRENT_SOURCE_DIR}/generated/default/earthworm_jim_hd_register.cpp")
  set_source_files_properties("${CMAKE_CURRENT_SOURCE_DIR}/generated/default/earthworm_jim_hd_register.cpp"
    PROPERTIES COMPILE_OPTIONS "-O0")
endif()

# setjmp/longjmp are only called through long-branch veneers, which codegen does
# not see through: tools/patch_setjmp.cmake rewrites those calls after every
# codegen (NOTES.md). setup.ps1 runs it; this runs it in the build's codegen step
# too, so a regenerate during a build never drops the fix. It is idempotent.
add_custom_command(
    OUTPUT "${CMAKE_CURRENT_SOURCE_DIR}/generated/default/codegen.build.stamp"
    APPEND
    COMMAND ${CMAKE_COMMAND} "-DGENERATED=${CMAKE_CURRENT_SOURCE_DIR}/generated/default"
            -P "${CMAKE_CURRENT_SOURCE_DIR}/../tools/patch_setjmp.cmake")
# Android: the registration unit is one function with one call per game function, which clang compiles in
# quadratic time (CI: over 25 minutes for earthworm_jim_hd_register.cpp). split_register.py moves the calls into
# chunks; it runs after every codegen, like the setjmp patch, and is idempotent.
if(ANDROID)
  add_custom_command(
    OUTPUT "${CMAKE_CURRENT_SOURCE_DIR}/generated/default/codegen.build.stamp"
    APPEND
    COMMAND python3 "${CMAKE_CURRENT_SOURCE_DIR}/../tools/ci/split_register.py"
            "${CMAKE_CURRENT_SOURCE_DIR}/generated/default/earthworm_jim_hd_register.cpp")
endif()

# Hooks and host code. OBJECT, never STATIC: an archive drops the strong hook
# symbols because the generated code already defines the weak ones.
set(EWJ_HOST_SOURCES
    src/settings.cpp
    src/paths.cpp
    src/hooks_input.cpp
    src/hooks_frame.cpp
    src/launcher_link.cpp
    src/shader_prepare.cpp
    src/achievement_chime.cpp
    src/achievements_export.cpp
    src/hotkeys.cpp
    src/cheats.cpp
    src/live_fix.cpp
    src/profile_fix.cpp
)
if(ANDROID)
    # Touch pad state (JNI from GameActivity), the GPU probe, and the XInput hook that reads the pad.
    list(APPEND EWJ_HOST_SOURCES
        src/android/android_pad.cpp
        src/android/android_jni.cpp
        src/android/mali_probe.cpp)
endif()
add_library(earthworm_jim_hd_common OBJECT ${EWJ_HOST_SOURCES})
rexglue_setup_host_library(earthworm_jim_hd_common)
# SDL3 is the SDK's own (SDL3.dll / libSDL3.so ship with it): the achievement chime's sound on Linux, and hiding the
# window of the shader warm-up (shader_prepare.cpp).
if(TARGET SDL3::SDL3-shared)
  target_link_libraries(earthworm_jim_hd_common PRIVATE SDL3::SDL3-shared)
elseif(TARGET SDL3::SDL3)
  target_link_libraries(earthworm_jim_hd_common PRIVATE SDL3::SDL3)
else()
  message(FATAL_ERROR "The SDK's SDL3 target is missing")
endif()
if(WIN32)
  target_link_libraries(earthworm_jim_hd_common PRIVATE comctl32)  # SetWindowSubclass (shader_prepare.cpp)
endif()
target_compile_definitions(earthworm_jim_hd_common PRIVATE EWJ_VERSION="${PROJECT_VERSION}"
  EWJ_DEV_AIDS=$<CONFIG:RelWithDebInfo>)  # test aids (EWJ_DEV_INPUT, EWJ_DUMP_IMAGE) in test builds only

if(ANDROID)
  # SDLActivity loads libmain.so and calls SDL_main in it: src/main.cpp defines it (the SDK v0.12.0 has no Android SDL_main).
  add_library(earthworm_jim_hd SHARED src/main.cpp)
  set_target_properties(earthworm_jim_hd PROPERTIES OUTPUT_NAME main)
  # 16 KB pages: required on recent Android devices.
  target_link_options(earthworm_jim_hd PRIVATE "-Wl,-z,max-page-size=16384")
elseif(WIN32)
  add_executable(earthworm_jim_hd WIN32 src/main.cpp src/game.rc)
else()
  add_executable(earthworm_jim_hd src/main.cpp)
  # Libraries shipped beside the program (AppImage, tarball, RecompLauncher's unpacked folder).
  set_target_properties(earthworm_jim_hd PROPERTIES BUILD_RPATH "$ORIGIN;$ORIGIN/lib" INSTALL_RPATH "$ORIGIN;$ORIGIN/lib")
endif()
# earthworm_jim_hd_game: the launcher is earthworm_jim_hd (launcher/CMakeLists.txt), the name players start.
if(NOT ANDROID)
  set_target_properties(earthworm_jim_hd PROPERTIES OUTPUT_NAME earthworm_jim_hd_game)
endif()

# The Xenos GPU backend (librexgpu-xenos.so) is the SDK's default on every platform, so the call is the same
# everywhere. The GPU_PLUGINS keyword does not exist in the SDK v0.12.0 installed on Android (CI run 16: "'GPU_PLUGINS'
# is not accepted", the keywords are NO_COPY and EXCLUDE).
rexglue_setup_target(earthworm_jim_hd)
target_link_libraries(earthworm_jim_hd PRIVATE earthworm_jim_hd_common)
if(ANDROID)
  target_link_libraries(earthworm_jim_hd PRIVATE log vulkan)  # liblog and the NDK's Vulkan loader
endif()
target_compile_definitions(earthworm_jim_hd PRIVATE EWJ_VERSION="${PROJECT_VERSION}" EWJ_DEV_AIDS=$<CONFIG:RelWithDebInfo>)
if(WIN32)
  string(REPLACE "." "," _ewj_commas "${PROJECT_VERSION}")
  set_source_files_properties(src/game.rc PROPERTIES COMPILE_DEFINITIONS "EWJ_VERSION_COMMAS=${_ewj_commas},0")
endif()
