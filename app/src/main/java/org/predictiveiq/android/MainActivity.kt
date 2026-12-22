package org.predictiveiq.android

import android.app.Activity
import android.content.Intent
import android.media.MediaPlayer
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.view.ViewGroup
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.VideoView
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.sqrt

class MainActivity : Activity() {
    private val executor = Executors.newSingleThreadExecutor()
    private val processing = AtomicBoolean(false)
    private var selectedUri: Uri? = null
    private lateinit var status: TextView
    private lateinit var videoView: VideoView
    private lateinit var playButton: Button
    private lateinit var pauseButton: Button
    private lateinit var stopButton: Button
    private var mediaReady = false
    private lateinit var tvSurface: SurfaceView
    private lateinit var tvStopButton: Button
    private var receiver: AtscIqFileReceiver? = null
    private var tvPlayback: AtscTvPlayback? = null
    @Volatile private var tvSurfaceReady = false
    private var pendingIq: Pair<Uri, String>? = null
    private val tvStarting = AtomicBoolean(false)

    companion object {
        private const val PICK_FILE = 4102
        private val mediaExtensions = setOf(
            "mp4", "m4v", "3gp", "webm", "mkv", "mp3", "m4a",
            "aac", "wav", "ogg", "flac", "ts", "mpeg", "mpg"
        )
        private val cf32Extensions = setOf("iq", "cf32", "cf32le", "cfile", "complex")
        private val cs8Extensions = setOf("cs8", "iq8", "s8")
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        status = TextView(this).apply {
            textSize = 16f
            text = "یک فایل انتخاب کنید؛ پردازش سازگار به‌صورت خودکار آغاز می‌شود."
            setPadding(0, 16, 0, 16)
        }

        tvSurface = SurfaceView(this).apply {
            setBackgroundColor(android.graphics.Color.BLACK)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                (240 * resources.displayMetrics.density).toInt()
            )
            holder.addCallback(object : SurfaceHolder.Callback {
                override fun surfaceCreated(holder: SurfaceHolder) {
                    tvSurfaceReady = true
                    tvPlayback?.setSurface(holder.surface)
                    pendingIq?.let { startTvReceiver(it.first, it.second) }
                }
                override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
                    tvPlayback?.setSurface(holder.surface)
                }
                override fun surfaceDestroyed(holder: SurfaceHolder) {
                    tvSurfaceReady = false
                    tvPlayback?.setSurface(null)
                }
            })
        }

        val chooseButton = Button(this).apply {
            text = "انتخاب فایل"
            setOnClickListener {
                val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "*/*"
                }
                startActivityForResult(intent, PICK_FILE)
            }
        }

        videoView = VideoView(this).apply {
            setBackgroundColor(android.graphics.Color.BLACK)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                (240 * resources.displayMetrics.density).toInt()
            )
            setOnPreparedListener {
                mediaReady = true
                setControlsEnabled(true)
                status.text = "رسانه آمادهٔ پخش است."
            }
            setOnCompletionListener {
                status.text = "پخش به پایان رسید."
            }
            setOnErrorListener { _, what, extra ->
                mediaReady = false
                setControlsEnabled(false)
                status.text = "این قالب رسانه در پخش‌کنندهٔ دستگاه پشتیبانی نشد (کد $what/$extra)."
                true
            }
        }

        playButton = Button(this).apply {
            text = "Play"
            isEnabled = false
            setOnClickListener {
                if (mediaReady) {
                    videoView.start()
                    status.text = "در حال پخش..."
                }
            }
        }
        pauseButton = Button(this).apply {
            text = "Pause"
            isEnabled = false
            setOnClickListener {
                if (mediaReady && videoView.isPlaying) {
                    videoView.pause()
                    status.text = "پخش مکث شد."
                }
            }
        }
        stopButton = Button(this).apply {
            text = "Stop"
            isEnabled = false
            setOnClickListener {
                if (mediaReady) {
                    videoView.pause()
                    videoView.seekTo(0)
                    status.text = "پخش متوقف و به ابتدای فایل برگشت."
                }
            }
        }

        tvStopButton = Button(this).apply {
            text = "توقف گیرندهٔ I/Q"
            isEnabled = false
            setOnClickListener {
                tvPlayback?.stop()
                tvPlayback = null
                receiver?.stop()
                receiver = null
                pendingIq = null
                tvStarting.set(false)
                status.text = "گیرنده متوقف شد؛ فایل اصلی دست‌نخورده باقی ماند."
                isEnabled = false
            }
        }

        val controls = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(playButton, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            addView(pauseButton, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            addView(stopButton, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        }

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 24, 24, 24)
            addView(chooseButton)
            addView(status)
            addView(videoView)
            addView(controls)
            addView(tvSurface)
            addView(tvStopButton)
        }
        setContentView(ScrollView(this).apply { addView(content) })
    }

    @Deprecated("Deprecated API retained for broad device compatibility")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != PICK_FILE || resultCode != RESULT_OK) return
        val uri = data?.data ?: return
        selectedUri = uri
        try {
            contentResolver.takePersistableUriPermission(
                uri, Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        } catch (_: Exception) {
            // Some document providers do not offer persistable permissions.
        }
        val name = queryDisplayName(uri) ?: "selected_file"
        handleSelectedFile(uri, name, contentResolver.getType(uri))
    }

    private fun queryDisplayName(uri: Uri): String? {
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (index >= 0) return cursor.getString(index)
            }
        }
        return uri.lastPathSegment
    }

    private fun handleSelectedFile(uri: Uri, name: String, mime: String?) {
        // Never start a second source while an ATSC receiver/player is active or starting.
        // The user must explicitly stop the current receiver before choosing another file.
        if (receiver != null || tvPlayback != null || tvStarting.get() || pendingIq != null) {
            status.text = "گیرندهٔ قبلی فعال یا در حال راه‌اندازی است؛ ابتدا «توقف گیرندهٔ I/Q» را بزنید."
            return
        }
        if (processing.get()) {
            status.text = "پردازش فایل قبلی هنوز تمام نشده است."
            return
        }
        val extension = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
        val isMedia = mime?.startsWith("audio/") == true ||
            mime?.startsWith("video/") == true ||
            extension in mediaExtensions

        if (extension in cs8Extensions) {
            pendingIq = uri to name
            status.text = "فایل CS8 واقعی انتخاب شد؛ گیرندهٔ ATSC 1.0 آماده‌سازی می‌شود..."
            if (tvSurfaceReady) startTvReceiver(uri, name)
            else status.text = "فایل CS8 انتخاب شد؛ منتظر آماده‌شدن صفحهٔ تلویزیون هستیم..."
            return
        }

        if (isMedia) {
            mediaReady = false
            setControlsEnabled(false)
            videoView.setVideoURI(uri)
            status.text = "فایل رسانه شناسایی شد؛ پس از آماده‌شدن، با Play پخش کنید."
            return
        }

        if (processing.compareAndSet(false, true)) {
            mediaReady = false
            setControlsEnabled(false)
            videoView.stopPlayback()
            status.text = "فایل انتخاب شد؛ بررسی داده و پردازش خودکار I/Q آغاز شد..."
            executor.execute { processIqFile(uri, name, extension) }
        } else {
            status.text = "پردازش فایل قبلی هنوز تمام نشده است."
        }
    }


    private fun startTvReceiver(uri: Uri, name: String) {
        if (!tvSurfaceReady || !tvStarting.compareAndSet(false, true)) return
        pendingIq = null
        mediaReady = false
        setControlsEnabled(false)
        tvStopButton.isEnabled = false
        status.text = "در حال راه‌اندازی گیرندهٔ واقعی ATSC 1.0 از فایل CS8..."
        executor.execute {
            try {
                val rx = AtscIqFileReceiver(this)
                val message = rx.startKmebSample(uri, name)
                receiver = rx
                val player = AtscTvPlayback { stats ->
                    runOnUiThread {
                        status.text = "تلویزیون ATSC 1.0\nوضعیت: ${stats.state}\nتصویر: ${stats.videoCodec} ${stats.width}×${stats.height}\nصدا: ${stats.audioCodec}\nفریم نمایش‌داده‌شده: ${stats.shown}\nفریم ازدست‌رفته: ${stats.dropped}\nخطاهای continuity: ${stats.ccErrors}\n\nورودی اصلی حفظ شده است؛ فایل ضبط‌شده به‌صورت حلقه‌ای خوانده می‌شود."
                    }
                }
                tvPlayback = player
                var startedMessage = ""
                for (attempt in 0 until 30) {
                    if (!tvSurfaceReady) break
                    startedMessage = player.startDefaultService(tvSurface.holder.surface)
                    if (startedMessage.startsWith("Selected ")) break
                    Thread.sleep(500)
                }
                runOnUiThread {
                    tvStopButton.isEnabled = receiver != null
                    if (startedMessage.startsWith("Selected ")) {
                        status.text = "$message\n$startedMessage"
                    } else {
                        status.text = "$message\n$startedMessage\nسرویس قابل‌پخش پیدا نشد؛ ممکن است ضبط کوتاه باشد یا قفل ATSC برقرار نشده باشد. گیرنده برای توقف دستی فعال مانده است."
                    }
                }
            } catch (t: Throwable) {
                tvPlayback?.stop()
                tvPlayback = null
                receiver?.stop()
                receiver = null
                runOnUiThread {
                    tvStopButton.isEnabled = false
                    status.text = "راه‌اندازی تلویزیون ناموفق بود: ${t.message}"
                }
            } finally {
                tvStarting.set(false)
            }
        }
    }

    private fun processIqFile(uri: Uri, name: String, extension: String) {
        var blocks = 0L
        var samples = 0L
        var squaredError = 0.0
        var acceptedBlocks = 0L
        var rejectedBlocks = 0L
        val predictor = IqPredictor()
        val diagnostics = IqSignalDiagnostics()
        var outputFile: File? = null
        try {
            val isCs8 = extension in cs8Extensions
            val isCf32 = extension in cf32Extensions
            if (!isCs8 && !isCf32) {
                throw IllegalArgumentException("فرمت فایل مشخص نیست. فایل باید پسوند .cs8 یا .cf32/.cfile داشته باشد.")
            }
            val fileSize = contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length } ?: -1L
            val bytesPerComplexSample = if (isCs8) 2L else 8L
            if (fileSize >= 0 && fileSize % bytesPerComplexSample != 0L) {
                throw IllegalArgumentException(
                    if (isCs8) "فایل CS8 باید شامل جفت‌بایت‌های I و Q باشد."
                    else "فایل CF32_LE باید مضربی از ۸ بایت باشد."
                )
            }

            val outputDir = File(filesDir, "processed-iq").apply { mkdirs() }
            outputFile = File(outputDir, "processed_iq_${System.currentTimeMillis()}.cf32")

            val raw = contentResolver.openInputStream(uri)
                ?: throw IllegalStateException("امکان خواندن فایل انتخاب‌شده وجود ندارد.")
            raw.use { input ->
                BufferedInputStream(input).use { buffered ->
                    BufferedOutputStream(outputFile.outputStream()).use { output ->
                        val bytes = ByteArray(8192)
                        while (true) {
                            var count = 0
                            while (count < bytes.size) {
                                val got = buffered.read(bytes, count, bytes.size - count)
                                if (got < 0) break
                                if (got == 0) continue
                                count += got
                            }
                            if (count == 0) break
                            if (count % bytesPerComplexSample.toInt() != 0) {
                                throw IllegalArgumentException("بخش پایانی فایل، نمونهٔ کامل I/Q ندارد.")
                            }

                            val source = if (isCs8) {
                                // CS8: signed int8 I,Q pairs; normalize to approximately [-1, 1).
                                FloatArray(count) { bytes[it].toInt().toFloat() / 128f }
                            } else {
                                val bb = ByteBuffer.wrap(bytes, 0, count).order(ByteOrder.LITTLE_ENDIAN)
                                val values = FloatArray(count / 4)
                                var index = 0
                                while (bb.remaining() >= 4) {
                                    val value = bb.float
                                    if (!value.isFinite()) {
                                        throw IllegalArgumentException("دادهٔ فایل شامل مقدار غیرمعتبر است؛ CF32_LE تأیید نشد.")
                                    }
                                    values[index++] = value
                                }
                                values
                            }

                            diagnostics.add(source, isCs8)
                            val predicted = predictor.trainAndPredict(source)
                            val validation = IqQualityValidator.evaluate(source, predicted)
                            // Prediction quality is diagnostic only. Never replace valid observed RF samples:
                            // even a low-NMSE estimate can erase modulation details needed by the ATSC decoder.
                            val selectedOutput = source
                            if (validation.accepted) acceptedBlocks++ else rejectedBlocks++
                            var blockError = 0.0
                            var i = 0
                            while (i < source.size) {
                                val di = source[i] - predicted[i]
                                val dq = source[i + 1] - predicted[i + 1]
                                val error = di * di + dq * dq
                                blockError += error
                                squaredError += error
                                i += 2
                            }
                            val blockMse = blockError / source.size.coerceAtLeast(2).toDouble()
                            predictor.setFeedback((1.0 / (1.0 + sqrt(blockMse))).toFloat())

                            val out = ByteBuffer.allocate(selectedOutput.size * 4).order(ByteOrder.LITTLE_ENDIAN)
                            selectedOutput.forEach { out.putFloat(it) }
                            output.write(out.array())

                            samples += source.size / 2
                            blocks++
                            if (blocks % 20L == 0L) {
                                val averageMse = squaredError / (2.0 * samples.coerceAtLeast(1))
                                val d = diagnostics.report()
                                runOnUiThread {
                                    status.text = "پردازش خودکار در حال انجام است\nفایل: $name\nبلوک‌ها: $blocks\nنمونه‌های مختلط: $samples\nخطای میانگین: ${"%.6g".format(Locale.US, averageMse)}\nبلوک با شباهت پیش‌بینی کافی (صرفاً آماری): $acceptedBlocks\nبلوک با شباهت ناکافی: $rejectedBlocks\n\n" + formatDiagnostics(d)
                                }
                            }
                        }
                    }
                }
            }

            if (blocks == 0L) throw IllegalArgumentException("فایل خالی است یا نمونهٔ کامل I/Q ندارد.")
            val finalOutput = outputFile
            val averageMse = squaredError / (2.0 * samples.coerceAtLeast(1))
            val diagnosticReport = diagnostics.report()
            runOnUiThread {
                status.text = "پردازش خودکار تمام شد.\nفرمت ورودی: ${if (isCs8) "CS8 (signed int8 I/Q)" else "CF32_LE (float32 I/Q)"}\nفایل ورودی: $name\nبلوک‌ها: $blocks\nنمونه‌های مختلط: $samples\nخطای میانگین: ${"%.6g".format(Locale.US, averageMse)}\nخروجی I/Q پردازش‌شده (نمونه‌های اصلی): ${finalOutput?.absolutePath}\n\n" + formatDiagnostics(diagnosticReport) + "\n\nخروجی شامل نمونه‌های واقعی ورودی است؛ پیش‌بینی فقط برای ارزیابی آماری استفاده شد و هیچ نمونهٔ دریافتی را جایگزین نکرد. گزارش سیگنال به‌تنهایی رمزگشایی تلویزیونی نیست؛ رمزگشایی ATSC/DVB هنوز پیاده‌سازی نشده است."
            }
        } catch (t: Throwable) {
            outputFile?.delete()
            runOnUiThread { status.text = "پردازش انجام نشد: ${t.message}" }
        } finally {
            processing.set(false)
        }
    }


    private fun formatDiagnostics(d: IqSignalDiagnostics.Report): String {
        return "گزارش سیگنال I/Q\n" +
            "DC مؤلفه I: ${"%.5f".format(Locale.US, d.dcI)}\n" +
            "DC مؤلفه Q: ${"%.5f".format(Locale.US, d.dcQ)}\n" +
            "RMS: ${"%.5f".format(Locale.US, d.rms)}\n" +
            "Peak: ${"%.5f".format(Locale.US, d.peak)}\n" +
            "نسبت توان Q/I: ${"%.4f".format(Locale.US, d.iqPowerRatio)}\n" +
            "همبستگی I/Q: ${"%.4f".format(Locale.US, d.iqCorrelation)}\n" +
            "نمونه‌های نزدیک اشباع: ${d.clippedSamples}"
    }

    private fun setControlsEnabled(enabled: Boolean) {
        playButton.isEnabled = enabled
        pauseButton.isEnabled = enabled
        stopButton.isEnabled = enabled
    }

    override fun onDestroy() {
        processing.set(false)
        executor.shutdownNow()
        tvPlayback?.stop()
        receiver?.stop()
        videoView.stopPlayback()
        super.onDestroy()
    }
}
