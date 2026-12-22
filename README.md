# Predictive-IQ-Android

Experimental Android application for real I/Q capture diagnostics and an integrated ATSC 1.0 file-receiver path.

## Supported input formats

- **CS8**: interleaved signed 8-bit integer samples, I then Q. Each complex sample is 2 bytes.
- **CF32_LE**: interleaved little-endian float32 samples, I then Q. Each complex sample is 8 bytes.

The extension must identify the format: `.cs8`, `.iq8`, `.s8` for CS8; `.cf32`, `.cf32le`, `.cfile`, `.complex`, or `.iq` for CF32_LE. Headerless raw IQ does not contain its own sample-rate, center-frequency, bandwidth, or modulation metadata.

## ATSC 1.0 receiver path (experimental integration)

The app includes the pinned OnAir-SDR Android native receiver and its MPEG-TS television playback components (GPL-3.0-or-later). When a CS8 file is selected, the app:

1. Opens the selected document read-only through Android's Storage Access Framework.
2. Uses the KMEB sample preset: 10.0 Msamples/s, 605 MHz center frequency, ATSC 1.0 / 8-VSB, 8 Msamples/s receiver output rate.
3. Passes the open file descriptor to the native receiver; it does not rewrite, rename, or delete the selected source.
4. Reads the discovered MPEG-TS service list, chooses a service with supported audio/video codecs, and connects the TS demux to Android MediaCodec and AudioTrack on a SurfaceView.

The pinned OnAir file source loops the recorded capture. This repeats the recorded programme; it is not live RF and does not create new future broadcast content. The integration must still pass a successful ARM64 native build and playback with the real KMEB capture before it can be considered verified. Some codecs may not be supported by the device.

## Prediction and diagnostics

For CF32_LE and non-receiver diagnostic paths, the app reads bounded blocks, runs a causal complex NLMS predictor, and evaluates prediction similarity using normalized error, correlation, finite-value checks, and power ratio. These are diagnostic metrics only.

**The output preserves the observed I/Q samples.** Predictor estimates are not substituted for received samples, because a numerically similar estimate can still damage modulation details. The original source document is read-only and output is saved separately under the app's private `files/processed-iq` directory as CF32_LE.

Signal diagnostics include I/Q DC offsets, RMS and peak levels, Q-to-I power ratio, I/Q correlation, and near-full-scale sample count. These indicators do not prove RF lock, lower BER, successful FEC, or a valid television programme.

## Important limits

- No predictor or matched filter can recreate unknown future broadcast content after the entire RF/input source is disconnected. It can only help with bounded short-gap concealment or already-buffered/already-recorded content.
- The KMEB recording is a real ATSC 1.0 CS8 sample under 1 GB, but its publisher reports that decoding may stop after a few seconds. A loop repeats the recorded samples; it cannot extend the unique programme duration.
- The integrated path is ATSC 1.0 8-VSB. It is not a DVB-S/S2 or ATSC 3.0 receiver.
- Ordinary media playback controls apply only to supported media files. Raw I/Q is never directly playable as audio/video.

## Third-party licensing

The imported OnAir-SDR components are licensed under GPL-3.0-or-later. See [licenses/OnAir-SDR-NOTICE.md](licenses/OnAir-SDR-NOTICE.md) and [licenses/OnAir-SDR-GPL-3.0.txt](licenses/OnAir-SDR-GPL-3.0.txt). A distributed combined application must meet the GPL source and notice requirements.

## Build

GitHub Actions runs an independent Kotlin compile check, builds the native ARM64 receiver, then packages it into the Android debug APK. The APK artifact is published only after both required build stages succeed.
