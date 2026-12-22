# Reusing the existing OnAir Android ATSC-to-TV path

Date: 2026-12-22

## Finding

The upstream OnAir Android source already contains more than an ATSC demodulator. It has a receiver Engine, a JNI bridge, a transport-stream packet tap, a Kotlin TV reader/player and a service demultiplexer. This is a more complete reuse target than writing a new JNI wrapper around AtscReceiver alone.

Inspected upstream files in `adswill/OnAir-SDR`:

- `android/native/src/jni_onair.cpp`
- `android/native/src/jni_tv.cpp`
- `android/app/src/main/java/io/github/adswill/onair/OnAirNative.kt`
- `android/app/src/main/java/io/github/adswill/onair/tv/TvNative.kt`
- `android/app/src/main/java/io/github/adswill/onair/tv/TvPlayer.kt`
- `android/app/src/main/java/io/github/adswill/onair/tv/TsDemux.kt`
- `android/native/CMakeLists.txt`
- `android/tools/build_native.sh`
- `android/README.md`

## Verified ATSC 1.0 path

In upstream `jni_onair.cpp`:

- Engine standard ID `3` is ATSC 1.0.
- The ATSC tuning defaults to 8 Msps, 6 MHz bandwidth and a minimum sample rate of 6.5 Msps.
- `nativeStart(...)` accepts source kind, file path, file format, file sample rate, tuned centre frequency, requested rate and receiver settings.
- For file input, format IDs are: 0 CS8, 1 CU8, 2 CF32, 3 CI16, 4 CU16.
- The file source is configured to loop (`b.file.loop = true`). This repeats the recorded capture; it does not create new live broadcast content.
- The engine starts with the selected standard and tuning.

In upstream `jni_tv.cpp`:

- The engine's transport packet tap feeds a bounded packet ring.
- `nativeTvServices()` returns the detected service/programme information.
- `nativeTvSelect(pids)` selects the PIDs for a chosen service.
- `nativeTvRead(buf, timeoutMs)` returns whole 188-byte MPEG-TS packets to Kotlin.
- The TV ring is bounded; if the reader falls behind, the oldest packets are dropped and counted.
- The native code also exposes TS packet statistics and subtitle support.

The Kotlin `TvPlayer.kt` consumes `nativeTvRead`; `TsDemux.kt` handles transport-stream service/programme data. Android's media decoders are used for elementary audio/video streams. This is the established architecture to reuse, rather than inventing a second TS transport path.

## Native build requirements

Upstream `android/tools/build_native.sh` builds `libonair.so` for `arm64-v8a`. Its documented build environment requires:

- Android NDK 27.2.12479018
- CMake >= 3.22 and make
- Rust stable with `aarch64-linux-android` target installed
- pkg-config and host development headers for HackRF, libusb and FFmpeg (the Android build supplies native stand-ins where appropriate)
- Python 3 for generated mode/result data
- JDK 21 for the upstream Android Gradle project

The Android native CMake configuration adds the complete OnAir root CMake project as a subdirectory, builds the shared `dect2core` target and links the JNI bridge against it. Rust is mandatory because parts of the core are implemented in Rust. This is not a two-source-file build.

## Recommended integration decision for this project

Do not copy only `atsc_rx.cpp` and `atsc.cpp`: the working Android route depends on the wider Engine/core, its Rust modules, source handling, TS packet tap, JNI classes and Kotlin TV player.

The next implementation should choose one of these controlled approaches:

1. Vendor/pin the compatible upstream core and port the minimum required Android native + TV Kotlin modules, preserving their GPL-3.0-or-later notices and source obligations; or
2. Build the upstream Android app/library as a separately maintained dependency and expose a narrow, documented handoff to this project's UI.

Before either route, pin an exact upstream commit and build its native library in CI. Then integrate the TV pipeline and verify that the debug APK contains `libonair.so` for `arm64-v8a`. Do not claim playback until a real, correctly described ATSC capture produces valid TS packets and a decodable service.

## Required file metadata

A raw I/Q file must be accompanied by at least its sample format, complex sample rate and centre frequency. For this ATSC path the channel must be tuned correctly and the 6 MHz channel centred at baseband; the receiver's stated minimum input rate is 6.5 Msps. A filename extension alone does not provide these values.

## Important limits

- Looping a file repeats the same recorded programme. It is not a live feed and cannot predict future frames that were never recorded.
- A complete loss of input cannot be repaired indefinitely by matched filtering or NLMS prediction.
- Keep the original capture intact. Only publish a derived TS file after validation; do not overwrite or delete the user's source file.
- No native receiver or ATSC playback has yet been integrated into `Predictive-IQ-Android` by this documentation change.
