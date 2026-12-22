// SPDX-License-Identifier: GPL-3.0-or-later
// Adapted from OnAir-SDR Android JNI declarations.
// Upstream: https://github.com/adswill/OnAir-SDR
// Copyright (C) 2026 Kristijonas Adomaitis and OnAir contributors

package io.github.adswill.onair

/**
 * JNI declarations matching the pinned OnAir-SDR native bridge.
 * Keep these package/class/method names aligned with jni_onair.cpp.
 * No native method is called until the ARM64 library is present and initialized.
 */
object OnAirNative {
    val loaded: Boolean = try {
        System.loadLibrary("onair")
        true
    } catch (_: UnsatisfiedLinkError) {
        false
    }

    const val SRC_SYNTH = 0
    const val SRC_FILE = 1
    const val SRC_RTLTCP = 2
    const val SRC_SPY = 3

    const val FORMAT_CS8 = 0
    const val FORMAT_CU8 = 1
    const val FORMAT_CF32 = 2
    const val FORMAT_CI16 = 3
    const val FORMAT_CU16 = 4

    external fun nativeInit(resultsDir: String): Boolean
    external fun nativeModeTable(): String
    external fun nativeSetMode(family: Int, subId: String): String
    external fun nativeStart(
        kind: Int,
        host: String,
        port: Int,
        path: String,
        fmt: Int,
        fileRate: Double,
        freqHz: Double,
        rate: Double,
        gainDb: Double,
        agc: Boolean,
        bias: Boolean,
        radio: String,
    ): String
    external fun nativeStop()
    external fun nativeRunning(): Boolean
    external fun nativeTelemetry(force: Boolean): String
    external fun nativeVersion(): String
}
