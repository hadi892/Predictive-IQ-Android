# Predictive-IQ-Android

Android application for an experimental closed-loop I/Q prediction and playback pipeline.

## Intended pipeline

```
I/Q source (file or stream)
        |
        v
Complex I/Q block reader
        |
        v
Adaptive predictor / matched-filter stage
        |
        +----> Predicted I/Q block store
        |                 |
        v                 v
Feedback controller <--- Output / decoder telemetry
        |
        +----> Update predictor for the next block
```

The loop is designed to continue until the user presses Stop. It keeps source samples, predicted samples, and reconstructed output separate. Each output block records whether it came from the source or the predictor.

## Current implementation scope

- Android file picker for selecting a complex-float I/Q file (CF32_LE: float32 I followed by float32 Q).
- Streaming block reader; it does not load the entire file into memory.
- Complex adaptive predictor with a normalized LMS update.
- Separate predicted-I/Q output file.
- Start / stop controls and live counters.

## Receiver status

This version implements the I/Q prediction loop and file pipeline. DVB-S/S2 carrier/timing recovery, demodulation, FEC decoding and MPEG-TS extraction are not yet integrated, so television playback is not claimed yet. The predictor estimates samples from learned history; it cannot guarantee valid future programme content after the source ends.

CF32_LE is headerless: each complex sample is 8 bytes (4-byte little-endian float I, then 4-byte little-endian float Q).

## Build

Open with Android Studio or use the included GitHub Actions workflow. CI builds a debug APK for Android SDK 35.

## License

Apache-2.0
