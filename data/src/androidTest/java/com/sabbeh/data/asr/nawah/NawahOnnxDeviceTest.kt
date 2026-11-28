package com.sabbeh.data.asr.nawah

import android.os.SystemClock
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.sabbeh.data.asr.vosk.WavPcm16Reader
import java.io.File
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * On-device Nawah check for the ONNX bundle.
 *
 * Push the pinned bundle, `fbank.onnx`, and the sample WAVs to
 * `/data/local/tmp/nawah`, then run:
 *
 * ```
 * adb shell mkdir -p /data/local/tmp/nawah
 * adb push <bundle-dir> /data/local/tmp/nawah      # graphs, config, tokenizer
 * adb push data/src/main/assets/nawah/fbank.onnx /data/local/tmp/nawah
 * adb push tools/asr-bench/.samples /data/local/tmp/nawah
 * adb install -r data/build/outputs/apk/androidTest/debug/data-debug-androidTest.apk
 * adb shell am instrument -w \
 *   -e class com.sabbeh.data.asr.nawah.NawahOnnxDeviceTest \
 *   com.sabbeh.data.test/androidx.test.runner.AndroidJUnitRunner
 * ```
 *
 * Latencies and transcripts are written to the test package's external files
 * dir for `tools/asr-bench/score.py`; transcripts are never logged.
 */
@RunWith(AndroidJUnit4::class)
class NawahOnnxDeviceTest {
    @Test
    fun transcribesPushedSamples() {
        val root = File("/data/local/tmp/nawah")
        assumeTrue("Push the Nawah bundle first", root.isDirectory)

        val model = NawahModel.load(root, File(root, FBANK_FILE).readBytes(), THREADS)
        val results = JSONArray()
        var decodeMillis = 0L
        var audioMillis = 0.0
        try {
            SAMPLES.forEach { id ->
                val wav = File(root, "$id.wav")
                assumeTrue("Missing sample $id", wav.isFile)
                val audio = WavPcm16Reader.read(wav)
                assertEquals(NawahConfig.EXPECTED_SAMPLE_RATE, audio.sampleRateHz)

                val started = SystemClock.elapsedRealtime()
                val text = model.transcribe(audio.samples)
                val elapsed = SystemClock.elapsedRealtime() - started
                decodeMillis += elapsed
                audioMillis += audio.samples.size * 1_000.0 / audio.sampleRateHz

                assertTrue("$id produced no text", text.isNotBlank())
                val timings = model.lastTimings
                results.put(
                    JSONObject()
                        .put("id", id)
                        .put("text", text)
                        .put("decodeMillis", elapsed)
                        .put("durationSeconds", audio.samples.size / audio.sampleRateHz.toDouble())
                        .put(
                            "timings",
                            timings?.let {
                                JSONObject()
                                    .put("fbankMillis", it.fbankMillis)
                                    .put("encoderMillis", it.encoderMillis)
                                    .put("decoderMillis", it.decoderMillis)
                                    .put("totalMillis", it.totalMillis)
                            }
                        )
                )
            }
        } finally {
            model.close()
        }

        val output = File(
            InstrumentationRegistry.getInstrumentation()
                .targetContext.getExternalFilesDir(null),
            RESULTS_FILE
        )
        output.writeText(
            JSONObject()
                .put("engine", "nawah-onnx-android")
                .put("label", "nawah-android")
                .put("machine", android.os.Build.MODEL)
                .put("host", "Android API ${android.os.Build.VERSION.SDK_INT}")
                .put("samples", results)
                .toString(2)
        )
        assertTrue(
            "Expected one result per sample",
            results.length() == SAMPLES.size
        )
        // Measured RTF is reported by score.py; it is not asserted so a slow
        // emulator or CI host does not turn a measurement into a flaky failure.
        check(decodeMillis / audioMillis > 0)
    }

    /**
     * Measures one sample with 1..4 intra-op threads. Run this on the target
     * phone before changing [THREADS]; the fastest value wins, not the largest.
     */
    @Test
    fun benchmarksDecodeThreads() {
        val root = File("/data/local/tmp/nawah")
        assumeTrue("Push the Nawah bundle first", root.isDirectory)
        val wav = File(root, "$BENCH_SAMPLE.wav")
        assumeTrue("Missing sample $BENCH_SAMPLE", wav.isFile)
        val audio = WavPcm16Reader.read(wav)
        val fbank = File(root, FBANK_FILE).readBytes()
        val results = JSONArray()

        THREAD_COUNTS.forEach { threads ->
            val model = NawahModel.load(root, fbank, threads)
            try {
                // One untimed warm-up per thread count keeps JIT and ORT graph
                // setup out of the measurement.
                model.transcribe(audio.samples)
                val started = SystemClock.elapsedRealtime()
                repeat(BENCH_RUNS) { model.transcribe(audio.samples) }
                val elapsed = SystemClock.elapsedRealtime() - started
                results.put(
                    JSONObject()
                        .put("threads", threads)
                        .put("meanMillis", elapsed.toDouble() / BENCH_RUNS)
                )
            } finally {
                model.close()
            }
        }

        val output = File(
            InstrumentationRegistry.getInstrumentation()
                .targetContext.getExternalFilesDir(null),
            THREAD_BENCH_FILE
        )
        output.writeText(
            JSONObject()
                .put("engine", "nawah-onnx-android")
                .put("sample", BENCH_SAMPLE)
                .put("machine", android.os.Build.MODEL)
                .put("runs", BENCH_RUNS)
                .put("results", results)
                .toString(2)
        )
        assertTrue(results.length() == THREAD_COUNTS.size)
    }

    private companion object {
        const val FBANK_FILE = "fbank.onnx"
        const val THREADS = 4
        const val RESULTS_FILE = "nawah-android.json"
        const val THREAD_BENCH_FILE = "nawah-thread-bench.json"
        const val BENCH_SAMPLE = "001002"
        const val BENCH_RUNS = 5
        val THREAD_COUNTS = listOf(1, 2, 3, 4)
        val SAMPLES = listOf(
            "001002", "103002", "103003", "108002", "108003", "112002",
            "112003", "112004", "113002", "113003", "114002", "114003"
        )
    }
}
