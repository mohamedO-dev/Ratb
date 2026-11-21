package com.sabbeh.app

import android.os.Debug
import android.os.SystemClock
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.sabbeh.data.asr.FileAsrModelRepository
import com.sabbeh.data.asr.download.ModelDownloader
import com.sabbeh.data.asr.install.ModelInstaller
import com.sabbeh.data.asr.network.AndroidNetworkStateProvider
import com.sabbeh.data.asr.store.ModelStore
import com.sabbeh.data.asr.vosk.VoskFileTranscriber
import com.sabbeh.data.asr.vosk.VoskModelCache
import com.sabbeh.data.asr.vosk.WavPcm16Reader
import com.sabbeh.domain.asr.AsrDownloadState
import com.sabbeh.domain.asr.AsrModelCatalog
import com.sabbeh.domain.asr.AsrModelInfo
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * On-device half of the ASR evaluation and the M5 exit check.
 *
 * The tooling in `tools/asr-bench` pushes the public sample WAVs and
 * `manifest.json` into app-private storage (`files/asr-bench`) with `run-as`,
 * then runs this test:
 *
 * ```
 * ./tools/asr-bench/run_android.sh
 * ```
 *
 * The first run downloads the pinned small Arabic model through the same
 * downloader/installer used by Settings. Results are written next to the input
 * as `vosk-android.json` for `score.py`; transcripts stay on the device and are
 * never logged.
 */
@RunWith(AndroidJUnit4::class)
class AsrBenchmarkTest {
    @Test
    fun transcribesArabicSamplesWithDownloadedModel() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val benchDir = File(context.filesDir, BENCH_DIR)
        val manifestFile = File(benchDir, MANIFEST_FILE)
        assumeTrue(
            "Push the sample manifest to ${manifestFile.absolutePath} first",
            manifestFile.isFile
        )

        val manifest = JSONObject(manifestFile.readText())
        val samples = manifest.getJSONArray("samples")
        assumeTrue("The sample manifest is empty", samples.length() > 0)

        val model = AsrModelCatalog.SmallArabic
        val modelDirectory = ensureModelDownloaded(context, model)
        val transcriber = VoskFileTranscriber(VoskModelCache())

        val loadStarted = SystemClock.elapsedRealtime()
        transcriber.preload(modelDirectory.absolutePath)
        val modelLoadMillis = SystemClock.elapsedRealtime() - loadStarted

        val results = JSONArray()
        for (index in 0 until samples.length()) {
            val sample = samples.getJSONObject(index)
            val wav = File(benchDir, sample.getString("wav"))
            assumeTrue("Missing sample ${wav.name}", wav.isFile)
            val audio = WavPcm16Reader.read(wav)

            val started = SystemClock.elapsedRealtime()
            val text = transcriber.transcribe(modelDirectory.absolutePath, wav)
            val elapsed = SystemClock.elapsedRealtime() - started
            Log.i(TAG, "decoded ${sample.getString("id")} in ${elapsed}ms")

            results.put(
                JSONObject()
                    .put("id", sample.getString("id"))
                    .put("durationSeconds", audio.samples.size / audio.sampleRateHz.toDouble())
                    .put("decodeMillis", elapsed)
                    .put("text", text)
            )
        }

        val memory = Debug.MemoryInfo()
        Debug.getMemoryInfo(memory)
        val resultsFile = File(benchDir, RESULTS_FILE)
        resultsFile.writeText(
            JSONObject()
                .put("engine", "vosk")
                .put("label", "vosk-android")
                .put(
                    "host",
                    "Android ${android.os.Build.VERSION.RELEASE} " +
                        "(API ${android.os.Build.VERSION.SDK_INT})"
                )
                .put("machine", android.os.Build.MODEL)
                .put("model", model.id)
                .put("modelBytes", ModelStore.directorySize(modelDirectory))
                .put("modelLoadMillis", modelLoadMillis)
                .put("peakRssMb", memory.totalPss / 1024)
                .put("samples", results)
                .toString(2)
        )

        // Empty transcripts are a measurement of the engine, not a harness
        // failure: the desktop and on-device numbers must agree on that.
        assertTrue(
            "Expected one result per sample",
            results.length() == samples.length()
        )
    }

    private suspend fun ensureModelDownloaded(
        context: android.content.Context,
        model: AsrModelInfo
    ): File {
        val store = ModelStore(File(context.filesDir, MODEL_ROOT))
        store.installedDirectory(model.id, model.sha256)?.let { return it }

        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val repository = FileAsrModelRepository(
            store = store,
            downloader = ModelDownloader(),
            installer = ModelInstaller(store),
            networkState = AndroidNetworkStateProvider(context),
            scope = scope,
            catalog = AsrModelCatalog.models
        )
        repository.download(model.id, requireUnmetered = false)
        val state = repository.downloadState.first {
            it is AsrDownloadState.Installed || it is AsrDownloadState.Failed
        }
        assertTrue("Model download failed: $state", state is AsrDownloadState.Installed)
        return checkNotNull(store.installedDirectory(model.id, model.sha256)) {
            "Installed model has no verified directory"
        }
    }

    private companion object {
        const val TAG = "SabbehAsrBench"
        const val BENCH_DIR = "asr-bench"
        const val MANIFEST_FILE = "manifest.json"
        const val RESULTS_FILE = "vosk-android.json"
        const val MODEL_ROOT = "asr-models"
    }
}
