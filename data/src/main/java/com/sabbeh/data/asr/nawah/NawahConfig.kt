package com.sabbeh.data.asr.nawah

import java.io.File
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * The subset of the Nawah bundle's `config.json` that the decoder needs.
 * Unknown fields (the full feature block, vocabulary strings) are ignored.
 */
@Serializable
internal data class NawahConfig(
    @SerialName("model_type") val modelType: String = EXPECTED_MODEL_TYPE,
    @SerialName("sample_rate") val sampleRate: Int = 16_000,
    @SerialName("blank_id") val blankId: Int = 0,
    @SerialName("vocab_size") val vocabSize: Int = 1024,
    @SerialName("joint_dim") val jointDim: Int = 384,
    @SerialName("pred_hidden") val predHidden: Int = 320,
    @SerialName("pred_layers") val predLayers: Int = 2,
    @SerialName("max_symbols_per_frame") val maxSymbolsPerFrame: Int = 10,
    val durations: List<Int> = DEFAULT_DURATIONS,
    @SerialName("features") val features: NawahFeatureConfig = NawahFeatureConfig(),
    @SerialName("id_to_token") val idToToken: List<String> = emptyList()
) {
    init {
        require(modelType == EXPECTED_MODEL_TYPE) {
            "Unsupported Nawah model type: $modelType"
        }
        require(sampleRate == EXPECTED_SAMPLE_RATE) {
            "Nawah expects $EXPECTED_SAMPLE_RATE Hz audio"
        }
        require(vocabSize > 0 && durations.isNotEmpty())
        require(blankId in 0 until vocabSize)
        require(maxSymbolsPerFrame > 0)
        require(predLayers > 0 && predHidden > 0)
        require(durations.all { it >= 0 })
        require(features.numMelBins == EXPECTED_MEL_BINS) {
            "Unexpected Nawah feature width"
        }
        require(features.inputScale == EXPECTED_INPUT_SCALE) {
            "Unexpected Nawah input scale"
        }
    }

    companion object {
        private val DEFAULT_DURATIONS = listOf(0, 1, 2, 3, 4)
        const val EXPECTED_MODEL_TYPE = "parakeet_tdt"
        const val EXPECTED_SAMPLE_RATE = 16_000
        const val EXPECTED_MEL_BINS = 128
        const val EXPECTED_INPUT_SCALE = 32_768f

        private val json = Json { ignoreUnknownKeys = true }

        fun parse(file: File): NawahConfig = json.decodeFromString(file.readText())
    }
}

/** Feature-extraction settings that the bundled fbank graph is pinned to. */
@Serializable
internal data class NawahFeatureConfig(
    @SerialName("num_mel_bins") val numMelBins: Int = 128,
    @SerialName("input_scale") val inputScale: Float = 32_768f
)

/**
 * Metaspace BPE detokenizer. The pinned tokenizer file is authoritative; the
 * `id_to_token` list in `config.json` is only a fallback for a damaged file.
 */
internal class NawahTokenizer private constructor(private val idToToken: List<String>) {
    fun decode(tokenIds: List<Int>): String {
        if (tokenIds.isEmpty()) return ""
        val builder = StringBuilder(tokenIds.size * 2)
        tokenIds.forEach { id ->
            if (id == BLANK_ID || id == UNK_ID || id !in idToToken.indices) return@forEach
            builder.append(idToToken[id].replace(METASPACE, ' '))
        }
        return builder.toString().trim()
    }

    internal fun vocabularySize(): Int = idToToken.size

    companion object {
        private const val BLANK_ID = 0
        private const val UNK_ID = 1
        private const val METASPACE = '\u2581'
        private val json = Json { ignoreUnknownKeys = true }

        fun load(tokenizerFile: File, fallback: List<String>): NawahTokenizer {
            val fromTokenizer = runCatching {
                val root = json.parseToJsonElement(tokenizerFile.readText()).jsonObject
                val vocab = root.getValue(MODEL).jsonObject.getValue(VOCAB).jsonObject
                val tokens = arrayOfNulls<String>(vocab.size)
                vocab.forEach { (token, idElement) ->
                    tokens[idElement.jsonPrimitive.int] = token
                }
                check(tokens.all { it != null }) { "Tokenizer has gaps" }
                tokens.map { checkNotNull(it) }
            }.getOrNull()

            val tokens = fromTokenizer?.takeIf { it.isNotEmpty() } ?: fallback
            require(tokens.isNotEmpty()) { "Nawah tokenizer has no vocabulary" }
            return NawahTokenizer(tokens)
        }

        private const val MODEL = "model"
        private const val VOCAB = "vocab"
    }
}
