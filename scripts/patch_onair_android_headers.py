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

# The pinned OnAir Android stub list predates one libusb call introduced by
# the Icom source. Keep USB hardware disabled in this build, but provide the
# missing ABI-compatible failure stub so the shared library can link.
stubs = repo / "android" / "native" / "src" / "stubs_ext.c"
stub_source = stubs.read_text()
needle = "KEEP long libusb_submit_transfer(void) { return -1; }\n#endif"
replacement = """KEEP long libusb_submit_transfer(void) { return -1; }
KEEP int libusb_bulk_transfer(void *dev_handle, unsigned char endpoint,
                              unsigned char *data, int length,
                              int *actual_length, unsigned int timeout) {
    (void)dev_handle; (void)endpoint; (void)data; (void)length;
    (void)actual_length; (void)timeout;
    return -12; /* LIBUSB_ERROR_NOT_SUPPORTED: no USB radio backend in this build. */
}
#endif"""
if "libusb_bulk_transfer(" not in stub_source:
    if needle not in stub_source:
        raise SystemExit("Expected libusb stub insertion point not found; refusing to patch unknown upstream source.")
    stubs.write_text(stub_source.replace(needle, replacement, 1))

# Other libusb entry points referenced by desktop-only USB radio drivers.
# Android file playback does not use physical USB devices; fail these cleanly.
extra_needle = "#endif\\nKEEP long swr_alloc_set_opts2"
extra_replacement = """KEEP int libusb_get_configuration(struct libusb_device_handle *dev,
                                  int *config) {
    (void)dev; (void)config; return -12;
}
KEEP int libusb_set_configuration(struct libusb_device_handle *dev,
                                  int config) {
    (void)dev; (void)config; return -12;
}
KEEP int libusb_get_port_numbers(struct libusb_device *dev,
                                 unsigned char *port_numbers, int port_numbers_len) {
    (void)dev; (void)port_numbers; (void)port_numbers_len; return -12;
}
#endif
KEEP long swr_alloc_set_opts2"""
if "libusb_get_configuration(" not in stub_source:
    if extra_needle not in stub_source:
        raise SystemExit("Expected libusb stub tail not found; refusing to patch unknown source.")
    stub_source = stub_source.replace(extra_needle, extra_replacement, 1)
    stubs.write_text(stub_source)

