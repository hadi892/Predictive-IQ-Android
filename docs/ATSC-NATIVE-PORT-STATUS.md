# ATSC native integration: verified API and build boundary

Date: 2026-12-22

## Verified upstream API

Inspected the public source in `adswill/OnAir-SDR`:

- `core/include/dect2/atsc/atsc_rx.h` (upstream blob: `1e919f15968f3a5f8b6454e7903eb01a58b4a7aa`)
- `core/include/dect2/atsc/atsc.h` (upstream blob: `919a692d3bcaf003d81ac710cf579c3dc5d4fa7a`)
- `core/include/dect2/atsc/atsc_tel.h` (upstream blob: `8cc89aa8df0aeee28f71b37fa1b0ed6231478adb`)
- `android/native/CMakeLists.txt` (upstream blob: `a2b30707b935015b437c2f5247709525900658fc`)

The receiver API is:

```cpp
dect2::AtscReceiver receiver;
receiver.configure(inputRateHz);
receiver.setPacketCallback([](const uint8_t* packets, size_t count, double seconds) {
    // count decoded 188-byte MPEG-TS packets
});
receiver.feed(complexFloatSamples, sampleCount);
receiver.flush();
```

The actual header also provides `telemetry(AtscTelemetry& out, uint64_t lastSeq)`, `detectLevel()`, `rateOk()`, `flush()`, `setBlocking(bool)`, and `setLevelTap(...)`. It does **not** declare a public `reset()` method. Telemetry is sequence-based: the caller supplies the last sequence it has consumed. The capture must be complex float at a supported rate (at least 6.5 Msps), with the 6 MHz ATSC channel centred at 0 Hz. The API does not accept a centre-frequency value; frequency translation/channel selection must therefore happen before `feed()` when the capture is not already centred.

The telemetry structure includes pilot/segment/field lock, TS flow, carrier offset, SNR, field count, RS clean/corrected/failed counts, field-sync misses, lock losses, decoder load, dropped fields and dropped packets. These are appropriate receiver-level feedback signals; sample-domain prediction correlation is not a substitute.

## Build boundary discovered

The upstream Android CMake file adds the upstream root CMake project as a subdirectory and links the Android shared library against `dect2core`. The upstream root CMake defines `dect2core` as a large shared core target and includes the ATSC source files among many other sources. This means the receiver has not yet been proven to build as a tiny two-file standalone library.

Consequently, do not add a guessed JNI wrapper or a guessed two-file CMake target to this app. The next engineering task is to determine the smallest reproducible upstream Android core build and its required compile definitions, generated headers, and third-party dependencies. Only after that succeeds should this project add the NDK/CMake toolchain and a JNI wrapper.

## Planned app-side contract

The app-side native interface should eventually:

1. Accept an explicitly declared sample format, sample rate, and channel-centre offset.
2. Convert signed interleaved CS8 to complex float without reordering I/Q.
3. Reject unknown metadata and unsupported sample rates rather than guessing.
4. Feed bounded blocks to `AtscReceiver` and write callback packets to a temporary TS file.
5. Expose receiver telemetry and TS packet counters to Kotlin.
6. Flush and close the TS output, validate packet alignment/sync, then atomically publish the completed output.
7. Preserve the original I/Q capture. The application must not delete or overwrite the user's source file.

A raw CS8 file without sample-rate and frequency metadata is insufficient to configure this receiver reliably. A CF32 file likewise needs a declared sample rate and centre/channel offset.

## Current implementation status

This document records source inspection only. No native ATSC library, JNI bridge, MPEG-TS output, or successful real-capture decode has been added by this change. The existing APK remains Kotlin-only and cannot yet decode ATSC television.
