#!/usr/bin/env python3
"""Stage host-only third-party headers without exposing host libc headers to Android Clang."""
from pathlib import Path
import shutil

repo = Path(".onair-src")
header_root = repo / "android" / "native" / "host-headers"
header_root.mkdir(parents=True, exist_ok=True)

# Copy only library header trees. Never add /usr/include itself to the Android
# compiler's include search path: that directory contains glibc headers.
header_names = (
    "libavcodec", "libavformat", "libavutil", "libswscale", "libswresample",
    "libhackrf", "libusb-1.0",
)
roots = (Path("/usr/include"), Path("/usr/include/x86_64-linux-gnu"))
for name in header_names:
    destination = header_root / name
    found = False
    for root in roots:
        source_dir = root / name
        if source_dir.is_dir():
            shutil.copytree(source_dir, destination, dirs_exist_ok=True)
            found = True
    if not found:
        raise SystemExit(f"Required host development headers not found: {name}")

cmake = repo / "CMakeLists.txt"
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
  # Only the staged library headers are visible; host glibc headers stay out of the NDK search path.
  target_include_directories(dect2core PRIVATE
    "${ONAIR_ROOT}/android/native/host-headers"
    "${ONAIR_ROOT}/android/native/host-headers/libusb-1.0"
  )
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
print("Staged third-party headers and isolated Android compilation from host libc headers.")
