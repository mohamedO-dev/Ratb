package com.sabbeh.domain.asr

import com.sabbeh.core.model.AsrEngine

/**
 * On-disk shape of a downloaded model. Vosk ships a zip that is extracted into
 * a directory; whisper.cpp ships a single GGML file.
 */
enum class AsrModelFormat {
    VOSK_ZIP,
    WHISPER_GGML
}

/**
 * A downloadable on-device ASR model. Sizes and checksums are pinned so the
 * model manager can show the download size, check free space, and reject a
 * corrupted or substituted download.
 */
data class AsrModelInfo(
    val id: String,
    val engine: AsrEngine,
    val displayName: String,
    val url: String,
    val sha256: String,
    val downloadBytes: Long,
    val installedBytes: Long,
    val format: AsrModelFormat = AsrModelFormat.VOSK_ZIP
)

/**
 * The reviewed model catalog. Only HTTPS sources with a pinned SHA-256 are
 * listed. An update requires a new entry and checksum, never an in-place URL
 * change.
 *
 * whisper.cpp files are the official quantized GGML releases (MIT) pinned in
 * `docs/ASR_EVALUATION.md`; the Vosk archives are Apache-2.0 releases.
 */
object AsrModelCatalog {
    const val SMALL_ARABIC_ID = "vosk-small-ar-0.3"
    const val MGB2_ARABIC_ID = "vosk-ar-mgb2-0.4"
    const val WHISPER_SMALL_ID = "whisper-small-q5_1"
    const val WHISPER_BASE_ID = "whisper-base-q5_1"
    const val WHISPER_TINY_ID = "whisper-tiny-q5_1"

    val SmallArabic = AsrModelInfo(
        id = SMALL_ARABIC_ID,
        engine = AsrEngine.VOSK,
        displayName = "Vosk small Arabic",
        url = "https://alphacephei.com/vosk/models/vosk-model-small-ar-0.3.zip",
        sha256 = "8696c91f39ec67a08c513845cfac26dbd4e81937be4fba25233e6c5435c18ca9",
        downloadBytes = 104_351_896,
        installedBytes = 301_225_955
    )

    val MgB2Arabic = AsrModelInfo(
        id = MGB2_ARABIC_ID,
        engine = AsrEngine.VOSK,
        displayName = "Vosk Arabic MGB-2",
        url = "https://alphacephei.com/vosk/models/vosk-model-ar-mgb2-0.4.zip",
        sha256 = "357469ae1bb4d7a3810c9cd6b86d33bc135898dfc134e6df8bc2ddd28c5fe77a",
        downloadBytes = 333_241_610,
        installedBytes = 698_195_675
    )

    val WhisperSmall = AsrModelInfo(
        id = WHISPER_SMALL_ID,
        engine = AsrEngine.WHISPER,
        displayName = "Whisper small (q5_1)",
        url = "https://huggingface.co/ggerganov/whisper.cpp/resolve/main/ggml-small-q5_1.bin",
        sha256 = "ae85e4a935d7a567bd102fe55afc16bb595bdb618e11b2fc7591bc08120411bb",
        downloadBytes = 190_085_487,
        installedBytes = 190_085_487,
        format = AsrModelFormat.WHISPER_GGML
    )

    val WhisperBase = AsrModelInfo(
        id = WHISPER_BASE_ID,
        engine = AsrEngine.WHISPER,
        displayName = "Whisper base (q5_1)",
        url = "https://huggingface.co/ggerganov/whisper.cpp/resolve/main/ggml-base-q5_1.bin",
        sha256 = "422f1ae452ade6f30a004d7e5c6a43195e4433bc370bf23fac9cc591f01a8898",
        downloadBytes = 59_707_625,
        installedBytes = 59_707_625,
        format = AsrModelFormat.WHISPER_GGML
    )

    val WhisperTiny = AsrModelInfo(
        id = WHISPER_TINY_ID,
        engine = AsrEngine.WHISPER,
        displayName = "Whisper tiny (q5_1)",
        url = "https://huggingface.co/ggerganov/whisper.cpp/resolve/main/ggml-tiny-q5_1.bin",
        sha256 = "818710568da3ca15689e31a743197b520007872ff9576237bda97bd1b469c3d7",
        downloadBytes = 32_152_673,
        installedBytes = 32_152_673,
        format = AsrModelFormat.WHISPER_GGML
    )

    val models: List<AsrModelInfo> = listOf(
        WhisperSmall,
        WhisperBase,
        WhisperTiny,
        SmallArabic,
        MgB2Arabic
    )

    val default: AsrModelInfo = WhisperSmall

    fun find(modelId: String): AsrModelInfo? = models.firstOrNull { it.id == modelId }

    fun defaultFor(engine: AsrEngine): AsrModelInfo? = when (engine) {
        AsrEngine.WHISPER -> WhisperSmall
        AsrEngine.VOSK -> SmallArabic
        AsrEngine.SYSTEM -> null
    }
}
