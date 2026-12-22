package org.predictiveiq.android

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

class MainActivity : Activity() {
    private val executor = Executors.newSingleThreadExecutor()
    private val running = AtomicBoolean(false)
    private var sourceUri: Uri? = null
    private lateinit var status: TextView
    private lateinit var startButton: Button
    private lateinit var stopButton: Button

    companion object { private const val PICK_IQ = 4102 }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        status = TextView(this).apply { textSize = 16f; text = "Select a CF32_LE I/Q file to begin." }
        val chooseButton = Button(this).apply {
            text = "Select I/Q file"
            setOnClickListener {
                val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "*/*"
                }
                startActivityForResult(intent, PICK_IQ)
            }
        }
        startButton = Button(this).apply {
            text = "Start prediction loop"
            setOnClickListener { startLoop() }
        }
        stopButton = Button(this).apply {
            text = "Stop"
            isEnabled = false
            setOnClickListener { running.set(false); status.text = "Stopping..." }
        }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 24, 24, 24)
            addView(chooseButton)
            addView(startButton)
            addView(stopButton)
            addView(status)
        }
        setContentView(ScrollView(this).apply { addView(content) })
    }

    @Deprecated("Deprecated API retained for broad device compatibility")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == PICK_IQ && resultCode == RESULT_OK) {
            sourceUri = data?.data
            status.text = if (sourceUri != null) "I/Q file selected. Ready." else "No file selected."
        }
    }

    private fun startLoop() {
        val uri = sourceUri
        if (uri == null) { status.text = "Select an I/Q file first."; return }
        if (!running.compareAndSet(false, true)) return
        startButton.isEnabled = false
        stopButton.isEnabled = true
        status.text = "Reading source and predicting blocks..."
        executor.execute {
            var samples = 0L
            var blocks = 0L
            var squaredError = 0.0
            val predictor = IqPredictor()
            try {
                val outputName = "predicted_iq_${System.currentTimeMillis()}.cf32"
                val outFile = java.io.File(cacheDir, outputName)
                contentResolver.openInputStream(uri)?.use { raw ->
                    BufferedInputStream(raw).use { input ->
                        BufferedOutputStream(outFile.outputStream()).use { output ->
                            val bytes = ByteArray(8192)
                            while (running.get()) {
                                var count = 0
                                while (count < bytes.size) {
                                    val got = input.read(bytes, count, bytes.size - count)
                                    if (got < 0) break
                                    count += got
                                }
                                if (count < 8) break
                                val usable = count - (count % 8)
                                val bb = ByteBuffer.wrap(bytes, 0, usable).order(ByteOrder.LITTLE_ENDIAN)
                                val source = FloatArray(usable / 4)
                                var p = 0
                                while (bb.remaining() >= 4) source[p++] = bb.float
                                val predicted = predictor.trainAndPredict(source)
                                var blockError = 0.0
                                var j = 0
                                while (j < source.size) {
                                    val di = source[j] - predicted[j]
                                    val dq = source[j + 1] - predicted[j + 1]
                                    val e = di * di + dq * dq
                                    squaredError += e
                                    blockError += e
                                    j += 2
                                }
                                val blockMse = blockError / (source.size.toDouble().coerceAtLeast(2.0))
                                val feedbackQuality = (1.0 / (1.0 + kotlin.math.sqrt(blockMse))).toFloat()
                                predictor.setFeedback(feedbackQuality)
                                val out = ByteBuffer.allocate(predicted.size * 4).order(ByteOrder.LITTLE_ENDIAN)
                                predicted.forEach { out.putFloat(it) }
                                output.write(out.array())
                                samples += source.size / 2
                                blocks++
                                if (blocks % 20L == 0L) {
                                    val avg = squaredError / (2.0 * samples.coerceAtLeast(1))
                                    runOnUiThread {
                                        status.text = "Running\nBlocks: $blocks\nComplex samples: $samples\nPrediction MSE: ${"%.6g".format(avg)}\nOutput: app cache/$outputName"
                                    }
                                }
                            }
                        }
                    }
                } ?: throw IllegalStateException("Cannot open selected file")
                runOnUiThread {
                    status.text = if (running.get()) "Source ended. Blocks: $blocks" else "Stopped. Blocks: $blocks"
                }
            } catch (t: Throwable) {
                runOnUiThread { status.text = "Error: ${t.message}" }
            } finally {
                running.set(false)
                runOnUiThread { startButton.isEnabled = true; stopButton.isEnabled = false }
            }
        }
    }

    override fun onDestroy() {
        running.set(false)
        executor.shutdownNow()
        super.onDestroy()
    }
}
