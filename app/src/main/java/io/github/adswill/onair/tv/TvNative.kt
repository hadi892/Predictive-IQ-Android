// SPDX-License-Identifier: GPL-3.0-or-later
// Adapted from OnAir-SDR Android JNI declarations.
// Upstream: https://github.com/adswill/OnAir-SDR
// Copyright (C) 2026 Kristijonas Adomaitis and OnAir contributors

package io.github.adswill.onair.tv

import io.github.adswill.onair.OnAirNative

/**
 * JNI declarations matching OnAir-SDR native/src/jni_tv.cpp.
 * MPEG-TS packet extraction is exposed here; decoding/playback is a separate stage.
 */
object TvNative {
    val loaded: Boolean get() = OnAirNative.loaded

    external fun nativeTvServices(): String
    external fun nativeTvSelect(pids: String): Boolean
    external fun nativeTvRead(buf: ByteArray, timeoutMs: Int): Int
    external fun nativeTvStats(): String
}
