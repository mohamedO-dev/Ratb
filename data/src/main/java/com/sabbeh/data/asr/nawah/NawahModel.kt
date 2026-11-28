package com.sabbeh.data.asr.nawah

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.LongBuffer

/**
 * Nawah-ASR-60M TDT inference over one installed bundle.
 *
 * Four graphs make up the pipeline:
 * `fbank` (Kaldi 128-mel, 25/10 ms, povey, no dither, `snip_edges=false`) →
 * `encoder` (int8 FastConformer) → `decoder` (2-layer LSTM predictor) +
 * `joiner` (TDT greedy over 1024 tokens and duration logits).
 *
 * The fbank graph is not part of the published ONNX export; it ships in the APK
 * (`nawah/fbank.onnx`) and expects the waveform in `[-1, 1]` because it applies
 * the model's ×32768 input scale itself.
 *
 * Not thread-safe: the engine serialises decodes because the sessions are shared
 * and memory pressure matters on phones. Reusable direct buffers and output
 * arrays keep the per-token decode loop allocation-free.
 */
@Suppress("TooManyFunctions", "LongParameterList") // Sessions plus decoder helpers.
internal class NawahModel private constructor(
    private val environment: OrtEnvironment,
    private val options: OrtSession.SessionOptions,
    private val fbank: OrtSession,
    private val encoder: OrtSession,
    private val decoder: OrtSession,
    private val joiner: OrtSession,
    private val config: NawahConfig,
    private val tokenizer: NawahTokenizer
) : AutoCloseable {
    private val stateSize = config.predHidden * config.predLayers

    /**
     * The predictor's hidden state is [predHidden] wide, but the exported
     * decoder projects its output to [jointDim] for the joiner.
     */
    private val predictionSize = config.jointDim

    private var waveScratch = FloatArray(0)
    private var featureScratch = FloatArray(0)
    private var encodedScratch = FloatArray(0)
    private var variableBuffer: FloatBuffer? = null

    private val decoderTokenBuffer = directLongBuffer(1)
    private val decoderHiddenBuffer = directFloatBuffer(stateSize)
    private val decoderCellBuffer = directFloatBuffer(stateSize)
    private val joinerEncoderBuffer = directFloatBuffer(config.jointDim)
    private val joinerPredictionBuffer = directFloatBuffer(predictionSize)
    private val joinerLogitsScratch = FloatArray(config.vocabSize + config.durations.size)

    /**
     * Last decode breakdown, for the device benchmark. Timing only; it never
     * contains transcript text.
     */
    @Volatile
    var lastTimings: NawahTimings? = null
        private set

    /**
     * Transcribes one utterance of 16 kHz mono PCM16. The input is normalized to
     * `[-1, 1]`; the fbank graph applies the model's ×32768 input scale itself.
     */
    fun transcribe(pcm: ShortArray): String {
        if (pcm.isEmpty()) return ""

        val started = System.nanoTime()
        val wave = waveFor(pcm)
        val features = computeFeatures(wave, pcm.size)
        val featuresDone = System.nanoTime()
        val encoded = runEncoder(features)
        val encodedDone = System.nanoTime()
        val text = tokenizer.decode(decode(encoded))
        val finished = System.nanoTime()

        lastTimings = NawahTimings(
            fbankMillis = millisBetween(started, featuresDone),
            encoderMillis = millisBetween(featuresDone, encodedDone),
            decoderMillis = millisBetween(encodedDone, finished),
            totalMillis = millisBetween(started, finished)
        )
        return text
    }

    override fun close() {
        runCatching { fbank.close() }
        runCatching { encoder.close() }
        runCatching { decoder.close() }
        runCatching { joiner.close() }
        runCatching { options.close() }
    }

    private class FeatureTensor(val data: FloatArray, val size: Int, val shape: LongArray)

    private class EncodedTensor(val data: FloatArray, val frames: Int, val dim: Int)

    private class DecoderState(
        val prediction: FloatArray,
        val hidden: FloatArray,
        val cell: FloatArray
    )

    private fun waveFor(pcm: ShortArray): FloatArray {
        if (waveScratch.size < pcm.size) waveScratch = FloatArray(pcm.size)
        for (index in pcm.indices) {
            waveScratch[index] = pcm[index].toFloat() / PCM_SCALE
        }
        return waveScratch
    }

    private fun computeFeatures(wave: FloatArray, sampleCount: Int): FeatureTensor {
        variableFloatTensor(wave, sampleCount, longArrayOf(sampleCount.toLong())).use { input ->
            fbank.run(mapOf(FBANK_INPUT to input)).use { result ->
                val tensor = result.outputTensor(FBANK_OUTPUT)
                val shape = tensor.info.shape
                check(shape.size == FEATURE_RANK && shape[1] == FEATURE_BINS) {
                    "Unexpected fbank output shape"
                }
                featureScratch = copyFloats(tensor, featureScratch)
                return FeatureTensor(featureScratch, elementCount(shape), shape)
            }
        }
    }

    private fun runEncoder(features: FeatureTensor): EncodedTensor {
        variableFloatTensor(features.data, features.size, features.shape).use { input ->
            encoder.run(mapOf(ENCODER_INPUT to input)).use { result ->
                val tensor = result.outputTensor(ENCODER_OUTPUT)
                val shape = tensor.info.shape
                check(shape.size == FEATURE_RANK) { "Unexpected encoder output rank" }
                val frames = shape[1].toInt()
                val dim = shape[2].toInt()
                check(dim == config.jointDim) { "Unexpected encoder hidden size" }
                encodedScratch = copyFloats(tensor, encodedScratch)
                return EncodedTensor(encodedScratch, frames, dim)
            }
        }
    }

    /**
     * Greedy TDT: start the predictor on blank, take the argmax token and
     * duration each step, advance `max(d, 1)` frames on blank, and after a token
     * advance `d` frames (capped at [NawahConfig.maxSymbolsPerFrame] symbols on
     * one frame when the duration is zero).
     */
    private fun decode(encoded: EncodedTensor): List<Int> {
        if (encoded.frames <= 0) return emptyList()

        var state = DecoderState(
            prediction = FloatArray(predictionSize),
            hidden = FloatArray(stateSize),
            cell = FloatArray(stateSize)
        )
        state = runDecoder(config.blankId.toLong(), state)
        val tokens = ArrayList<Int>()
        var frame = 0
        var symbolsOnFrame = 0

        while (frame < encoded.frames) {
            val logits = runJoiner(encoded, frame, state.prediction)
            val token = bestToken(logits)
            val duration = config.durations[bestDuration(logits)]

            if (token == config.blankId) {
                frame += maxOf(duration, 1)
                symbolsOnFrame = 0
                continue
            }

            tokens.add(token)
            state = runDecoder(token.toLong(), state)
            symbolsOnFrame += 1
            frame += duration
            if (duration > 0) {
                symbolsOnFrame = 0
            } else if (symbolsOnFrame >= config.maxSymbolsPerFrame) {
                frame += 1
                symbolsOnFrame = 0
            }
        }
        return tokens
    }

    private fun bestToken(logits: FloatArray): Int {
        check(logits.size >= config.vocabSize) { "Joiner returned too few logits" }
        var best = 0
        var bestValue = Float.NEGATIVE_INFINITY
        for (index in 0 until config.vocabSize) {
            if (logits[index] > bestValue) {
                bestValue = logits[index]
                best = index
            }
        }
        return best
    }

    private fun bestDuration(logits: FloatArray): Int {
        check(logits.size >= config.vocabSize + config.durations.size) {
            "Joiner returned too few duration logits"
        }
        var best = 0
        var bestValue = Float.NEGATIVE_INFINITY
        for (index in config.durations.indices) {
            val value = logits[config.vocabSize + index]
            if (value > bestValue) {
                bestValue = value
                best = index
            }
        }
        return best
    }

    private fun runDecoder(token: Long, state: DecoderState): DecoderState {
        val stateShape = longArrayOf(
            config.predLayers.toLong(),
            1,
            config.predHidden.toLong()
        )
        decoderTokenBuffer.clear()
        decoderTokenBuffer.put(token)
        decoderTokenBuffer.flip()
        decoderHiddenBuffer.clear()
        decoderHiddenBuffer.put(state.hidden)
        decoderHiddenBuffer.flip()
        decoderCellBuffer.clear()
        decoderCellBuffer.put(state.cell)
        decoderCellBuffer.flip()

        val tokenTensor = OnnxTensor.createTensor(
            environment,
            decoderTokenBuffer,
            longArrayOf(1, 1)
        )
        val hiddenTensor = OnnxTensor.createTensor(
            environment,
            decoderHiddenBuffer,
            stateShape
        )
        val cellTensor = OnnxTensor.createTensor(
            environment,
            decoderCellBuffer,
            stateShape
        )
        try {
            decoder.run(
                mapOf(
                    DECODER_TOKEN to tokenTensor,
                    DECODER_HIDDEN to hiddenTensor,
                    DECODER_CELL to cellTensor
                )
            ).use { result ->
                copyFloatsInto(result.outputTensor(DECODER_PREDICTION), state.prediction)
                copyFloatsInto(result.outputTensor(DECODER_HIDDEN_OUT), state.hidden)
                copyFloatsInto(result.outputTensor(DECODER_CELL_OUT), state.cell)
                return state
            }
        } finally {
            tokenTensor.close()
            hiddenTensor.close()
            cellTensor.close()
        }
    }

    private fun runJoiner(encoded: EncodedTensor, frame: Int, prediction: FloatArray): FloatArray {
        val offset = frame * encoded.dim
        joinerEncoderBuffer.clear()
        joinerEncoderBuffer.put(encoded.data, offset, encoded.dim)
        joinerEncoderBuffer.flip()
        joinerPredictionBuffer.clear()
        joinerPredictionBuffer.put(prediction, 0, prediction.size)
        joinerPredictionBuffer.flip()

        val encoderTensor = OnnxTensor.createTensor(
            environment,
            joinerEncoderBuffer,
            longArrayOf(1, encoded.dim.toLong())
        )
        val predTensor = OnnxTensor.createTensor(
            environment,
            joinerPredictionBuffer,
            longArrayOf(1, prediction.size.toLong())
        )
        try {
            joiner.run(
                mapOf(JOINER_ENCODER to encoderTensor, JOINER_PREDICTION to predTensor)
            ).use { result ->
                copyFloatsInto(result.outputTensor(JOINER_LOGITS), joinerLogitsScratch)
            }
            return joinerLogitsScratch
        } finally {
            encoderTensor.close()
            predTensor.close()
        }
    }

    private fun variableFloatTensor(data: FloatArray, size: Int, shape: LongArray): OnnxTensor {
        var buffer = variableBuffer
        if (buffer == null || buffer.capacity() < size) {
            buffer = directFloatBuffer(size)
            variableBuffer = buffer
        }
        buffer.clear()
        buffer.put(data, 0, size)
        buffer.flip()
        return OnnxTensor.createTensor(environment, buffer, shape)
    }

    private fun OrtSession.Result.outputTensor(name: String): OnnxTensor =
        get(name).orElseThrow() as OnnxTensor

    companion object {
        const val ENCODER_FILE = "encoder.int8.onnx"
        const val DECODER_FILE = "decoder.onnx"
        const val JOINER_FILE = "joiner.onnx"
        const val CONFIG_FILE = "config.json"
        const val TOKENIZER_FILE = "tokenizer_bpe1024.json"
        const val FBANK_ASSET = "nawah/fbank.onnx"

        /**
         * Optional pre-converted ORT graphs. When a developer drops one of these
         * beside the ONNX files, ORT loads the flattened graph instead; the
         * pinned download still ships the portable ONNX names.
         */
        const val ENCODER_ORT_FILE = "encoder.int8.ort"
        const val DECODER_ORT_FILE = "decoder.ort"
        const val JOINER_ORT_FILE = "joiner.ort"

        /** Optional quantized decoder/joiner exports. */
        const val DECODER_QUANTIZED_FILE = "decoder.int8.onnx"
        const val JOINER_QUANTIZED_FILE = "joiner.int8.onnx"

        private const val PCM_SCALE = 32_768f
        private const val FEATURE_BINS = 128L
        private const val FEATURE_RANK = 3
        private const val NANOS_PER_MILLI = 1_000_000L

        private const val FBANK_INPUT = "wav"
        private const val FBANK_OUTPUT = "feats"
        private const val ENCODER_INPUT = "features"
        private const val ENCODER_OUTPUT = "encoded"
        private const val DECODER_TOKEN = "token"
        private const val DECODER_HIDDEN = "h"
        private const val DECODER_CELL = "c"
        private const val DECODER_PREDICTION = "pred"
        private const val DECODER_HIDDEN_OUT = "h_out"
        private const val DECODER_CELL_OUT = "c_out"
        private const val JOINER_ENCODER = "enc"
        private const val JOINER_PREDICTION = "pred"
        private const val JOINER_LOGITS = "logits"

        /**
         * Loads one bundle. [fbankBytes] is the fbank graph shipped in the APK
         * because the published ONNX repository does not include it.
         *
         * @throws NawahUnavailableException when ONNX Runtime cannot load on this
         *   ABI; the model installation itself is fine.
         */
        @Suppress(
            "LongMethod",
            "TooGenericExceptionCaught",
            "ThrowsCount"
        ) // Release every graph on failure; one linear load is easier to audit.
        fun load(modelDir: File, fbankBytes: ByteArray, threads: Int): NawahModel {
            val config = NawahConfig.parse(requireFile(modelDir, CONFIG_FILE))
            val tokenizer = NawahTokenizer.load(
                requireFile(modelDir, TOKENIZER_FILE),
                config.idToToken
            )
            require(tokenizer.vocabularySize() == config.vocabSize) {
                "Tokenizer/config vocabulary mismatch"
            }

            val environment = try {
                OrtEnvironment.getEnvironment()
            } catch (error: UnsatisfiedLinkError) {
                throw NawahUnavailableException(error)
            }
            val options = OrtSession.SessionOptions().apply {
                setIntraOpNumThreads(threads.coerceAtLeast(1))
                setInterOpNumThreads(1)
                setExecutionMode(OrtSession.SessionOptions.ExecutionMode.SEQUENTIAL)
                setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
                setMemoryPatternOptimization(true)
                setCPUArenaAllocator(true)
            }

            var fbank: OrtSession? = null
            var encoder: OrtSession? = null
            var decoder: OrtSession? = null
            var joiner: OrtSession? = null
            try {
                fbank = environment.createSession(fbankBytes, options)
                encoder = environment.createSession(
                    requireGraph(
                        modelDir,
                        base = ENCODER_FILE,
                        ort = ENCODER_ORT_FILE
                    ).absolutePath,
                    options
                )
                decoder = environment.createSession(
                    requireGraph(
                        modelDir,
                        base = DECODER_FILE,
                        ort = DECODER_ORT_FILE,
                        quantized = DECODER_QUANTIZED_FILE
                    ).absolutePath,
                    options
                )
                joiner = environment.createSession(
                    requireGraph(
                        modelDir,
                        base = JOINER_FILE,
                        ort = JOINER_ORT_FILE,
                        quantized = JOINER_QUANTIZED_FILE
                    ).absolutePath,
                    options
                )
                return NawahModel(
                    environment = environment,
                    options = options,
                    fbank = fbank,
                    encoder = encoder,
                    decoder = decoder,
                    joiner = joiner,
                    config = config,
                    tokenizer = tokenizer
                )
            } catch (error: UnsatisfiedLinkError) {
                closeQuietly(fbank, encoder, decoder, joiner, options)
                throw NawahUnavailableException(error)
            } catch (error: Throwable) {
                closeQuietly(fbank, encoder, decoder, joiner, options)
                throw error
            }
        }

        private fun closeQuietly(
            fbank: OrtSession?,
            encoder: OrtSession?,
            decoder: OrtSession?,
            joiner: OrtSession?,
            options: OrtSession.SessionOptions
        ) {
            runCatching { fbank?.close() }
            runCatching { encoder?.close() }
            runCatching { decoder?.close() }
            runCatching { joiner?.close() }
            runCatching { options.close() }
        }

        private fun requireGraph(
            dir: File,
            base: String,
            ort: String,
            quantized: String? = null
        ): File {
            val candidates = listOfNotNull(ort, quantized, base)
            return candidates
                .map { File(dir, it) }
                .firstOrNull(File::isFile)
                ?: error("Missing Nawah graph: $base")
        }

        private fun requireFile(dir: File, name: String): File {
            val file = File(dir, name)
            check(file.isFile) { "Missing Nawah bundle file: $name" }
            return file
        }

        private fun copyFloats(tensor: OnnxTensor, reuse: FloatArray): FloatArray {
            val buffer = tensor.floatBuffer
            val size = elementCount(tensor.info.shape)
            check(buffer.remaining() >= size) {
                "Tensor buffer is smaller than its shape: buffer=${buffer.remaining()}, " +
                    "shape=${tensor.info.shape.contentToString()}"
            }
            val target = if (reuse.size >= size) reuse else FloatArray(size)
            buffer.get(target, 0, size)
            return target
        }

        private fun copyFloatsInto(tensor: OnnxTensor, target: FloatArray) {
            val buffer = tensor.floatBuffer
            val size = elementCount(tensor.info.shape)
            check(target.size >= size) {
                "Tensor output is larger than its destination: target=${target.size}, " +
                    "shape=${tensor.info.shape.contentToString()}"
            }
            check(buffer.remaining() >= size) {
                "Tensor buffer is smaller than its shape: buffer=${buffer.remaining()}, " +
                    "shape=${tensor.info.shape.contentToString()}"
            }
            buffer.get(target, 0, size)
        }

        private fun elementCount(shape: LongArray): Int {
            var count = 1L
            shape.forEach { count *= it }
            check(count in 1..Int.MAX_VALUE) { "Tensor is too large" }
            return count.toInt()
        }

        private fun directFloatBuffer(size: Int): FloatBuffer = ByteBuffer
            .allocateDirect(size * Float.SIZE_BYTES)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()

        private fun directLongBuffer(size: Int): LongBuffer = ByteBuffer
            .allocateDirect(size * Long.SIZE_BYTES)
            .order(ByteOrder.nativeOrder())
            .asLongBuffer()

        private fun millisBetween(started: Long, finished: Long): Long =
            (finished - started) / NANOS_PER_MILLI
    }
}

/** Timing breakdown for one Nawah decode. Contains no transcript text. */
internal data class NawahTimings(
    val fbankMillis: Long,
    val encoderMillis: Long,
    val decoderMillis: Long,
    val totalMillis: Long
)

/** ONNX Runtime could not load its native library for this device ABI. */
class NawahUnavailableException(cause: Throwable) :
    IllegalStateException("ONNX Runtime is unavailable", cause)
