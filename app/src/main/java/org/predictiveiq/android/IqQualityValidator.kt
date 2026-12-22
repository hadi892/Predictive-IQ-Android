package org.predictiveiq.android

import kotlin.math.sqrt

/** Independent block-level gate. A poor prediction never replaces source samples. */
object IqQualityValidator {
    data class Result(
        val accepted: Boolean,
        val nmse: Double,
        val correlation: Double,
        val powerRatio: Double,
        val reason: String
    )

    fun evaluate(source: FloatArray, predicted: FloatArray): Result {
        if (source.size != predicted.size || source.isEmpty() || source.size % 2 != 0)
            return Result(false, Double.POSITIVE_INFINITY, 0.0, 0.0, "اندازهٔ بلوک نامعتبر")
        var error = 0.0
        var sourcePower = 0.0
        var predictionPower = 0.0
        var dot = 0.0
        for (i in source.indices step 2) {
            val si=source[i].toDouble(); val sq=source[i+1].toDouble()
            val pi=predicted[i].toDouble(); val pq=predicted[i+1].toDouble()
            if (!si.isFinite() || !sq.isFinite() || !pi.isFinite() || !pq.isFinite())
                return Result(false, Double.POSITIVE_INFINITY, 0.0, 0.0, "نمونهٔ غیرمتناهی")
            val di=si-pi; val dq=sq-pq
            error += di*di+dq*dq
            sourcePower += si*si+sq*sq
            predictionPower += pi*pi+pq*pq
            dot += si*pi+sq*pq
        }
        if (sourcePower <= 1e-18)
            return Result(false, Double.POSITIVE_INFINITY, 0.0, 0.0, "توان ورودی نزدیک صفر")
        val nmse=error/sourcePower
        val corr=(dot/sqrt(sourcePower*predictionPower).coerceAtLeast(1e-18)).coerceIn(-1.0,1.0)
        val ratio=predictionPower/sourcePower
        val accepted=nmse<=0.10 && corr>=0.95 && ratio in 0.80..1.20
        val reason=if(accepted) "پیش‌بینی تأیید شد" else "کیفیت پیش‌بینی کافی نیست؛ دادهٔ اصلی حفظ شد"
        return Result(accepted,nmse,corr,ratio,reason)
    }
}
