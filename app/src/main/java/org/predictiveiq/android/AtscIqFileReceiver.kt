package org.predictiveiq.android

import android.content.Context
import android.net.Uri
import android.os.ParcelFileDescriptor
import io.github.adswill.onair.OnAirNative
import io.github.adswill.onair.tv.TvNative
import java.util.concurrent.atomic.AtomicBoolean

/**
 * ATSC 1.0 file-source adapter for the OnAir-SDR native receiver.
 *
 * Passes Android's already-open file descriptor to native code through
 * /proc/self/fd/N. No second copy is made, and the selected original is never
 * modified or deleted. OnAir loops the recorded capture; it is not live RF.
 */
class AtscIqFileReceiver(private val context: Context) {
    data class Config(
        val sampleRateHz: Double,
        val centerFrequencyHz: Double,
        val maxBytes: Long = 999_999_999L,
    ) {
        init {
            require(sampleRateHz >= 6_500_000.0) { "ATSC 1.0 needs at least 6.5 Msps input." }
            require(centerFrequencyHz > 0.0)
            require(maxBytes in 2L..999_999_999L)
        }
    }

    private val started = AtomicBoolean(false)
    private var sourceFd: ParcelFileDescriptor? = null

    /** Verified settings for the 203.8 MB KMEB ATSC sample in the OnAir sample library. */
    @Synchronized
    fun startKmebSample(uri: Uri, displayName: String): String =
        start(uri, displayName, Config(sampleRateHz = 10_000_000.0, centerFrequencyHz = 605_000_000.0))

    @Synchronized
    fun start(uri: Uri, displayName: String, config: Config): String {
        check(OnAirNative.loaded) { "کتابخانهٔ گیرندهٔ ARM64 در APK موجود نیست." }
        check(!started.get()) { "گیرنده از قبل فعال است." }

        val extension = displayName.substringAfterLast('.', "").lowercase()
        require(extension in setOf("cs8", "iq8", "s8")) {
            "این مسیر فعلاً فقط فایل واقعی CS8 (I,Q signed 8-bit) را می‌پذیرد."
        }

        val pfd = context.contentResolver.openFileDescriptor(uri, "r")
            ?: throw IllegalStateException("فایل انتخاب‌شده قابل بازکردن نیست.")
        try {
            val size = pfd.statSize
            require(size > 0L && size <= config.maxBytes) {
                "اندازهٔ فایل باید مشخص و کمتر از یک گیگابایت باشد."
            }
            require(size % 2L == 0L) { "فایل CS8 باید شامل جفت‌بایت‌های کامل I و Q باشد." }

            if (!OnAirNative.nativeInit(context.filesDir.absolutePath)) {
                throw IllegalStateException("راه‌اندازی موتور OnAir ناموفق بود.")
            }

            // OnAir family 1 maps to engine standard 3 (ATSC 1.0 / 8-VSB).
            val mode = OnAirNative.nativeSetMode(1, "")
            require(mode.isNotBlank()) { "تنظیم حالت ATSC 1.0 پذیرفته نشد." }

            // JNI explicitly supports /proc/self/fd/N for Android's picked-file descriptors.
            val nativePath = "/proc/self/fd/${pfd.fd}"
            val error = OnAirNative.nativeStart(
                OnAirNative.SRC_FILE,
                "",
                0,
                nativePath,
                OnAirNative.FORMAT_CS8,
                config.sampleRateHz,
                config.centerFrequencyHz,
                8_000_000.0,
                0.0,
                false,
                false,
                "",
            )
            require(error.isBlank() && OnAirNative.nativeRunning()) {
                error.ifBlank { "موتور گیرنده شروع نشد." }
            }

            sourceFd = pfd
            started.set(true)
            return "ATSC 1.0 started; the original file is being read directly without copying."
        } catch (failure: Throwable) {
            try { pfd.close() } catch (_: Exception) {}
            throw failure
        }
    }

    fun servicesJson(): String {
        check(started.get() && TvNative.loaded)
        return TvNative.nativeTvServices()
    }

    fun selectServicePids(pids: String): Boolean {
        check(started.get() && TvNative.loaded)
        return TvNative.nativeTvSelect(pids)
    }

    fun readTransportPackets(buffer: ByteArray, timeoutMs: Int = 250): Int {
        check(started.get() && TvNative.loaded)
        require(buffer.size >= 188 && buffer.size % 188 == 0)
        return TvNative.nativeTvRead(buffer, timeoutMs)
    }

    @Synchronized
    fun stop() {
        if (OnAirNative.loaded && OnAirNative.nativeRunning()) OnAirNative.nativeStop()
        started.set(false)
        try { sourceFd?.close() } catch (_: Exception) {}
        sourceFd = null
    }
}
