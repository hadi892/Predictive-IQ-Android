// SPDX-License-Identifier: GPL-3.0-or-later
// Adapted from OnAir-SDR Android diagnostics.
package io.github.adswill.onair.diag

import android.util.Log

/** Minimal log facade required by the imported TV playback pipeline. */
object AppLog {
    fun i(tag: String, message: String) { Log.i(tag, message) }
    fun e(tag: String, message: String, error: Throwable? = null) {
        if (error == null) Log.e(tag, message) else Log.e(tag, message, error)
    }
}
