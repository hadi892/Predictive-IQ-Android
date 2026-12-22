package org.predictiveiq.android

import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Streaming diagnostics for interleaved complex I/Q samples.
 * These measurements describe the file; they do not demodulate or identify a broadcast.
 */
class IqSignalDiagnostics {
    data class Report(
        val complexSamples: Long,
        val dcI: Double,
        val dcQ: Double,
        val rms: Double,
        val peak: Double,
        val iqPowerRatio: Double,
        val iqCorrelation: Double,
        val clippedSamples: Long
    )

    private var count = 0L
    private var sumI = 0.0
    private var sumQ = 0.0
    private var sumI2 = 0.0
    private var sumQ2 = 0.0
    private var sumIQ = 0.0
    private var totalPower = 0.0
    private var peak = 0.0
    private var clipped = 0L

    fun add(interleavedIq: FloatArray, cs8Input: Boolean) {
        require(interleavedIq.size % 2 == 0)
        var i = 0
        while (i < interleavedIq.size) {
            val x = interleavedIq[i].toDouble()
            val y = interleavedIq[i + 1].toDouble()
            require(x.isFinite() && y.isFinite()) { "I/Q contains a non-finite value" }
            val ax = abs(x)
            val ay = abs(y)
            sumI += x
            sumQ += y
            sumI2 += x * x
            sumQ2 += y * y
            sumIQ += x * y
            totalPower += x * x + y * y
            peak = maxOf(peak, ax, ay)
            if (if (cs8Input) ax >= (127.0 / 128.0) || ay >= (127.0 / 128.0) else ax >= 0.999 || ay >= 0.999) {
                clipped++
            }
            count++
            i += 2
        }
    }

    fun report(): Report {
        if (count == 0L) return Report(0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0)
        val meanI = sumI / count
        val meanQ = sumQ / count
        val varI = (sumI2 / count - meanI * meanI).coerceAtLeast(0.0)
        val varQ = (sumQ2 / count - meanQ * meanQ).coerceAtLeast(0.0)
        val covariance = sumIQ / count - meanI * meanQ
        val corr = if (varI > 1e-18 && varQ > 1e-18) {
            (covariance / sqrt(varI * varQ)).coerceIn(-1.0, 1.0)
        } else 0.0
        val ratio = if (sumI2 > 1e-18) sumQ2 / sumI2 else 0.0
        return Report(
            complexSamples = count,
            dcI = meanI,
            dcQ = meanQ,
            rms = sqrt(totalPower / (2.0 * count)),
            peak = peak,
            iqPowerRatio = ratio,
            iqCorrelation = corr,
            clippedSamples = clipped
        )
    }
}
