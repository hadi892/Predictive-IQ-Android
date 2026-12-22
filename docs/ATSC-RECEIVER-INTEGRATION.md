# ATSC 1.0 receiver integration plan

## Purpose

This project must decode a real ATSC 1.0 (8-VSB) I/Q capture into an MPEG transport stream (188-byte TS packets), then play the selected programme's video and audio. A float I/Q file is not itself a playable TV programme.

## Verified receiver implementation to reuse

The upstream project `adswill/OnAir-SDR` contains an ATSC 1.0 receiver implementation:

- `core/include/dect2/atsc/atsc_rx.h`: `AtscReceiver` API.
- `core/src/atsc/atsc_rx.cpp`: complex-sample front end, channel filtering/resampling, carrier and symbol timing recovery, equalisation and field synchronisation.
- `core/include/dect2/atsc/atsc.h` and `core/src/atsc/atsc.cpp`: 8-VSB field decoding, trellis/Viterbi, de-interleaving, Reed-Solomon (207,187), de-randomisation and 188-byte transport packets.
- `android/native/src/jni_tv.cpp`, `android/app/src/main/java/io/github/adswill/onair/tv/TvNative.kt`, `TvPlayer.kt`, and `TsDemux.kt`: Android transport-stream hand-off, service/PID selection, PES assembly, MediaCodec video and AudioTrack audio playback.

The upstream receiver's `AtscReceiver` accepts complex float samples, requires at least 6.5 Msps, and expects the 6 MHz channel centred at 0 Hz. The ATSC symbol rate is approximately 10.762238 Msymbol/s. The receiver already has its own matched-filter/resampler and timing/carrier loops; a generic sample predictor must not replace these stages.

## Required pipeline in this app

1. Read the capture's metadata: sample format, sample rate, centre frequency, channel offset and byte order. Reject unknown or incomplete metadata instead of guessing.
2. Convert CS8 (signed interleaved I,Q) to complex float without changing sample order or inventing samples.
3. Channelise the 6 MHz ATSC channel and pass complex samples to `AtscReceiver`.
4. Receive decoded 188-byte TS packets from the receiver callback.
5. Parse PAT/PMT, select a programme, assemble PES packets, and feed the phone's video/audio decoders.
6. Maintain a bounded TS playback buffer. On a short input interruption, continue only with packets already buffered; when the buffer empties, pause/report loss rather than inventing the future programme.
7. Save each one-second processing result to a temporary file and atomically rename it as the latest output only after the block is complete. Keep the original capture intact until validation succeeds.

## Predictive filtering and feedback rules

- The ATSC receiver's matched filter and carrier/timing/equaliser loops are the primary signal-recovery path.
- A predictor may estimate a short missing/corrupted interval only when the interval is explicitly identified as missing. It must not replace every observed I/Q sample with a one-step forecast.
- Validate a candidate repair against receiver lock, field sync, Viterbi metrics, RS correction/failure counts, TS continuity counters and decoded audio/video continuity. Sample-domain correlation alone does not establish a correct TV decode.
- Feed back measured receiver quality to adjust repair strength and buffer policy. Preserve the unmodified samples whenever the repair does not improve decoder-level measurements.

## Build and licensing

The Android native receiver is not present in this project's current Kotlin-only APK. Integration therefore requires an Android NDK/CMake build of the receiver core plus a small JNI bridge, and packaging the resulting `arm64-v8a` library. The upstream implementation is GPL-3.0-or-later; any copied or linked derivative distributed from this project must comply with that licence and retain required notices/source availability.

## Current status

- The current app can read CS8/CF32 files and write a separate CF32 file.
- It does not yet contain the ATSC 1.0 demodulator, MPEG-TS service demultiplexer, or a verified TV playback path.
- The current NLMS predictor is not a substitute for an ATSC receiver and must not be described as decoding TV.
- No real broadcast I/Q capture has yet been successfully decoded end-to-end by this app.
