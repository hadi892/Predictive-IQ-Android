package org.predictiveiq.android

import kotlin.math.sqrt

/** Complex-valued adaptive predictor. Arrays are interleaved I,Q float pairs. */
class IqPredictor(private val taps: Int = 16, private var stepSize: Float = 0.08f) {
    private val historyI = FloatArray(taps)
    private val historyQ = FloatArray(taps)
    private var cursor = 0

    init { require(taps > 0) }

    fun setFeedback(quality: Float) {
        stepSize = 0.01f + 0.09f * quality.coerceIn(0f, 1f)
    }

    fun predictNext(): Pair<Float, Float> {
        var pi = 0f
        var pq = 0f
        for (k in 0 until taps) {
            val idx = (cursor - 1 - k + taps) % taps
            pi += historyI[idx] / taps
            pq += historyQ[idx] / taps
        }
        return pi to pq
    }

    fun trainAndPredict(block: FloatArray): FloatArray {
        require(block.size % 2 == 0)
        val out = FloatArray(block.size)
        var n = 0
        while (n < block.size) {
            val (pi, pq) = predictNext()
            val actualI = block[n]
            val actualQ = block[n + 1]
            out[n] = pi
            out[n + 1] = pq

            val errorI = actualI - pi
            val errorQ = actualQ - pq
            val gain = stepSize / sqrt(pi * pi + pq * pq + 1e-8f)
            val last = (cursor - 1 + taps) % taps
            historyI[last] += (gain * errorI).coerceIn(-0.25f, 0.25f)
            historyQ[last] += (gain * errorQ).coerceIn(-0.25f, 0.25f)
            historyI[cursor] = actualI
            historyQ[cursor] = actualQ
            cursor = (cursor + 1) % taps
            n += 2
        }
        return out
    }
}
