# Need for Speed: Shift - ReXGlue Recompiled Project
cmake_minimum_required(VERSION 3.25)
project(shift LANGUAGES CXX)

set(CMAKE_CXX_STANDARD 23)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

if (REXSDK_DIR)
  add_subdirectory("${REXSDK_DIR}" rexglue-sdk)
else ()
  find_package(rexglue 0.16.1 REQUIRED CONFIG)
endif ()
rexglue_project(shift OUTPUT_DIR generated/default)

set(SHIFT_SOURCES src/test_pad.cpp src/app_layer.cpp src/phone_waits.cpp src/race_state.cpp src/race_report.cpp src/scene_layout.cpp src/savings.cpp src/start_options.cpp src/menu_pictures.cpp)
if (ANDROID)
  list(APPEND SHIFT_SOURCES src/android_glue.cpp)
endif ()
add_library(shift_common OBJECT ${SHIFT_SOURCES})
rexglue_setup_host_library(shift_common)

if (ANDROID)
  add_library(shift SHARED src/main.cpp)
elseif (WIN32)
  add_executable(shift WIN32 src/main.cpp)
else ()
  add_executable(shift src/main.cpp)
endif ()
rexglue_setup_target(shift)
target_link_libraries(shift PRIVATE shift_common)

if (ANDROID)
  # Every call between two functions of the game went through a table that another library could change. None does.
  target_link_options(shift PRIVATE -Wl,-Bsymbolic-functions)
  # The game's code keeps no buffers on the host's stack to protect.
  target_compile_options(shift_recompiled PRIVATE -fno-stack-protector -U_FORTIFY_SOURCE $<$<STREQUAL:${ANDROID_ABI},arm64-v8a>:-mtune=cortex-a78>)
endif ()
