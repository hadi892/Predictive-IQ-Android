# Predictive-IQ-Android

Experimental Android application for block-based complex I/Q prediction with conservative quality gating.

## Supported input formats

- **CS8**: interleaved signed 8-bit integer samples, I then Q. Each complex sample is 2 bytes. Values are normalized by 128 before prediction.
- **CF32_LE**: interleaved little-endian float32 samples, I then Q. Each complex sample is 8 bytes.

The extension must identify the format: `.cs8`, `.iq8`, `.s8` for CS8; `.cf32`, `.cf32le`, `.cfile`, `.complex`, or `.iq` for CF32_LE. Headerless raw IQ does not contain its own sample-rate, center-frequency, bandwidth, or modulation metadata; those values must be known separately.

## Processing and validation

- Reads input incrementally in bounded blocks; it does not load the complete capture into memory.
- Uses a causal complex NLMS predictor.
- Evaluates each block using normalized mean-square error, real-vector correlation, finite-value checks, and output/source power ratio.
- Computes streaming capture diagnostics: I/Q DC offsets, RMS level, peak level, Q-to-I power ratio, I/Q correlation, and near-full-scale sample count. These are signal-health indicators, not proof of a valid RF channel or modulation lock.
- A block is written from the predictor only when it passes the configured gate. Otherwise, the original block is written unchanged.
- The selected source document is read-only. Prediction output is saved separately under the app's private `files/predicted-iq` directory as CF32_LE.

## Capture diagnostics and metadata

The app reports basic statistics while reading the capture. They can help identify DC offset, severe I/Q imbalance, clipping, or unusually low signal level. A raw headerless capture still requires externally known sample rate, center frequency, occupied bandwidth, and modulation standard before a standards-compliant receiver can be configured. No automatic frequency or broadcast identification is claimed.

## Important limits

This quality gate measures similarity to the observed source block. It is not proof of improved demodulation, lower bit-error rate, valid ATSC/DVB framing, or recoverable future programme content. The predictor cannot recreate unknown future samples once the RF source is absent.

ATSC 1.0 8-VSB demodulation, equalization, trellis/Viterbi decoding, Reed-Solomon processing, MPEG transport-stream extraction, and audio/video playback from decoded I/Q are **not implemented**. ATSC 3.0 and DVB-S/S2 are also not implemented. Direct playback controls apply only when the user selects an ordinary supported media file.

## Build

GitHub Actions builds a debug APK using the repository workflow and Android SDK 35.
