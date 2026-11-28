package com.sabbeh.domain.asr

import com.sabbeh.core.model.AsrEngine

/**
 * On-disk shape of a downloaded model. Vosk ships a zip that is extracted into
 * a directory; Nawah ships several ONNX graphs plus its config and tokenizer,
 * all stored in one directory.
 */
enum class AsrModelFormat {
    VOSK_ZIP,
    NAWAH_ONNX_BUNDLE
}

/** One pinned file in a multi-file model bundle. */
data class AsrModelFile(val name: String, val url: String, val sha256: String, val bytes: Long)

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
    val format: AsrModelFormat = AsrModelFormat.VOSK_ZIP,
    /** Non-empty for bundle formats; each file is downloaded and verified separately. */
    val files: List<AsrModelFile> = emptyList()
)

/**
 * The reviewed model catalog. Only HTTPS sources with a pinned SHA-256 are
 * listed. An update requires a new entry and checksum, never an in-place URL
 * change.
 *
 * The Vosk archives are Apache-2.0 releases; Nawah is the pinned ONNX export
 * described in `docs/ASR_EVALUATION.md`.
 */
object AsrModelCatalog {
    const val SMALL_ARABIC_ID = "vosk-small-ar-0.3"
    const val MGB2_ARABIC_ID = "vosk-ar-mgb2-0.4"
    const val NAWAH_SMALL_ID = "nawah-asr-60m-int8"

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

    private const val NAWAH_ONNX_ROOT =
        "https://huggingface.co/oddadmix/Nawah-ASR-60M-Max-Arabic-ONNX/resolve/main"

    /**
     * Nawah-ASR-60M (62.7M Parakeet-style TDT, int8 encoder) from the official
     * ONNX export. The Kaldi fbank graph is not part of that repo; it ships in
     * `data/src/main/assets/nawah/fbank.onnx` and is loaded from the APK.
     */
    val NawahSmall = AsrModelInfo(
        id = NAWAH_SMALL_ID,
        engine = AsrEngine.NAWAH,
        displayName = "Nawah 60M (int8)",
        url = "https://huggingface.co/oddadmix/Nawah-ASR-60M-Max-Arabic-ONNX",
        sha256 = "6d7844faf7f1258ff40e9dd56702255d14d31e8a83cdf0b008efa200f54ff0cb",
        downloadBytes = 71_830_395,
        installedBytes = 71_830_395,
        format = AsrModelFormat.NAWAH_ONNX_BUNDLE,
        files = listOf(
            AsrModelFile(
                name = "encoder.int8.onnx",
                url = "$NAWAH_ONNX_ROOT/encoder.int8.onnx",
                sha256 = "6d7844faf7f1258ff40e9dd56702255d14d31e8a83cdf0b008efa200f54ff0cb",
                bytes = 61_802_504
            ),
            AsrModelFile(
                name = "decoder.onnx",
                url = "$NAWAH_ONNX_ROOT/decoder.onnx",
                sha256 = "2d9c052cb356b92f934b59c7c3d2f1a21fb90ba22133964b92ca1665ded1ccd7",
                bytes = 8_381_676
            ),
            AsrModelFile(
                name = "joiner.onnx",
                url = "$NAWAH_ONNX_ROOT/joiner.onnx",
                sha256 = "8299c4e9c09268a4917f136579f77d4d55b8eda8a1d94eaa592bb1cf58127e40",
                bytes = 1_585_012
            ),
            AsrModelFile(
                name = "config.json",
                url = "$NAWAH_ONNX_ROOT/config.json",
                sha256 = "7b28d2a8469642a7a7fb83c9e294bb023573b6a830af12396f91206502d8bd9a",
                bytes = 9_689
            ),
            AsrModelFile(
                name = "tokenizer_bpe1024.json",
                url = "$NAWAH_ONNX_ROOT/tokenizer_bpe1024.json",
                sha256 = "874f6f6823fb90371a29a2eee746556491857ac1ec50c7fc3ee798c262e65354",
                bytes = 51_514
            )
        )
    )

    val models: List<AsrModelInfo> = listOf(
        NawahSmall,
        SmallArabic,
        MgB2Arabic
    )

    val default: AsrModelInfo = NawahSmall

    fun find(modelId: String): AsrModelInfo? = models.firstOrNull { it.id == modelId }

    fun defaultFor(engine: AsrEngine): AsrModelInfo? = when (engine) {
        AsrEngine.VOSK -> SmallArabic
        AsrEngine.NAWAH -> NawahSmall
        AsrEngine.SYSTEM -> null
    }
}
