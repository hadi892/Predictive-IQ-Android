#!/usr/bin/env python3
"""Keep Linux host development headers behind the Android NDK sysroot.

OnAir's Android build uses host FFmpeg/libusb/HackRF headers for declarations only.
Debian pkg-config adds /usr/include/x86_64-linux-gnu as an ordinary -I path,
which can shadow NDK system headers (notably sys/cdefs.h) during cross-compilation.
"""
from pathlib import Path

cmake = Path(".onair-src/CMakeLists.txt")
source = cmake.read_text()
old = """target_include_directories(dect2core PUBLIC ${HACKRF_INCLUDE_DIRS})
if(NOT ANDROID AND NOT IOS)
  target_link_directories(dect2core PUBLIC ${HACKRF_LIBRARY_DIRS})
endif()
target_include_directories(dect2core PRIVATE ${LIBUSB_INCLUDE_DIRS})
if(ANDROID OR IOS)
  # Cross-compiling: the headers found on the build machine are enough to compile; its libraries are not for this CPU. The Android
  # library (android/native) provides the few libusb / FFmpeg entry points itself.
  target_include_directories(dect2core PRIVATE ${FFMPEG_INCLUDE_DIRS})
else()
  target_link_directories(dect2core PUBLIC ${LIBUSB_LIBRARY_DIRS})
  target_link_libraries(dect2core PUBLIC ${HACKRF_LIBRARIES} ${LIBUSB_LIBRARIES} PkgConfig::FFMPEG)
endif()
"""
new = """if(ANDROID)
  # These are host-only headers. Search them only after the NDK sysroot so that
  # host glibc headers can never override Android's libc headers.
  foreach(_host_inc IN LISTS HACKRF_INCLUDE_DIRS LIBUSB_INCLUDE_DIRS FFMPEG_INCLUDE_DIRS)
    if(_host_inc)
      target_compile_options(dect2core PRIVATE "-idirafter" "${_host_inc}")
    endif()
  endforeach()
else()
  target_include_directories(dect2core PUBLIC ${HACKRF_INCLUDE_DIRS})
  target_include_directories(dect2core PRIVATE ${LIBUSB_INCLUDE_DIRS})
  if(NOT IOS)
    target_link_directories(dect2core PUBLIC ${HACKRF_LIBRARY_DIRS} ${LIBUSB_LIBRARY_DIRS})
    target_link_libraries(dect2core PUBLIC ${HACKRF_LIBRARIES} ${LIBUSB_LIBRARIES} PkgConfig::FFMPEG)
  else()
    target_include_directories(dect2core PRIVATE ${FFMPEG_INCLUDE_DIRS})
  endif()
endif()
"""
if old not in source:
    raise SystemExit("Expected OnAir CMake include block not found; refusing to patch an unknown upstream layout.")
cmake.write_text(source.replace(old, new, 1))
print("Patched Android host-header search order: NDK sysroot remains first.")
