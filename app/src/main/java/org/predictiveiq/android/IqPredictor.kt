package org.predictiveiq.android

import kotlin.math.max

/**
 * Causal complex one-step NLMS predictor.
 * Input/output arrays contain interleaved float32 I,Q samples.
 * The predictor is an estimator; its output must pass an independent quality gate
 * before it is allowed to replace source samples.
 */
class IqPredictor(
    private val taps: Int = 16,
    private var stepSize: Float = 0.04f
) {
    private val historyI = FloatArray(taps)
    private val historyQ = FloatArray(taps)
    private val weightsI = FloatArray(taps)
    private val weightsQ = FloatArray(taps)
    private var cursor = 0
    private var seen = 0L

    init { require(taps > 0) }

    fun setFeedback(quality: Float) {
        // Conservative bounded adaptation; poor quality reduces the learning rate.
        stepSize = (0.005f + 0.045f * quality.coerceIn(0f, 1f)).coerceIn(0.005f, 0.05f)
    }

    fun predictNext(): Pair<Float, Float> {
        var pi = 0f
        var pq = 0f
        for (k in 0 until taps) {
            val idx = (cursor - 1 - k + taps) % taps
            val xi = historyI[idx]
            val xq = historyQ[idx]
            val wi = weightsI[k]
            val wq = weightsQ[k]
            pi += wi * xi - wq * xq
            pq += wi * xq + wq * xi
        }
        return pi to pq
    }

    fun trainAndPredict(block: FloatArray): FloatArray {
        require(block.size % 2 == 0)
        val out = FloatArray(block.size)
        var n = 0
        while (n < block.size) {
            val actualI = block[n]
            val actualQ = block[n + 1]
            val (pi, pq) = predictNext()
            // Warm-up samples pass through unchanged: no fabricated zero prefix.
            val warmed = seen >= taps
            out[n] = if (warmed) pi else actualI
            out[n + 1] = if (warmed) pq else actualQ

            if (warmed) {
                val errorI = actualI - pi
                val errorQ = actualQ - pq
                var norm = 1e-6f
                for (k in 0 until taps) {
                    val idx = (cursor - 1 - k + taps) % taps
                    norm += historyI[idx] * historyI[idx] + historyQ[idx] * historyQ[idx]
                }
                val mu = stepSize / norm
                for (k in 0 until taps) {
                    val idx = (cursor - 1 - k + taps) % taps
                    val xi = historyI[idx]
                    val xq = historyQ[idx]
                    // Complex LMS: w += mu * error * conjugate(x)
                    val gradI = errorI * xi + errorQ * xq
                    val gradQ = errorQ * xi - errorI * xq
                    weightsI[k] = (weightsI[k] + mu * gradI).coerceIn(-4f, 4f)
                    weightsQ[k] = (weightsQ[k] + mu * gradQ).coerceIn(-4f, 4f)
                }
            }

            historyI[cursor] = actualI
            historyQ[cursor] = actualQ
            cursor = (cursor + 1) % taps
            seen++
            n += 2
        }
        return out
    }
}
