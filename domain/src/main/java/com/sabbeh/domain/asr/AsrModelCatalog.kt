package com.sabbeh.domain.asr

import com.sabbeh.core.model.AsrEngine

/**
 * A downloadable on-device ASR model. Sizes and checksums are pinned so the
 * model manager can show the download size, check free space, and reject a
 * corrupted or substituted archive.
 */
data class AsrModelInfo(
    val id: String,
    val engine: AsrEngine,
    val displayName: String,
    val url: String,
    val sha256: String,
    val downloadBytes: Long,
    val installedBytes: Long
)

/**
 * The reviewed model catalog. Only HTTPS sources with a pinned SHA-256 are
 * listed. Models stay Apache-2.0 Vosk releases at fixed URLs; an update requires
 * a new entry and checksum, never an in-place URL change.
 */
object AsrModelCatalog {
    const val SMALL_ARABIC_ID = "vosk-small-ar-0.3"
    const val MGB2_ARABIC_ID = "vosk-ar-mgb2-0.4"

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

    val models: List<AsrModelInfo> = listOf(SmallArabic, MgB2Arabic)

    val default: AsrModelInfo = SmallArabic

    fun find(modelId: String): AsrModelInfo? = models.firstOrNull { it.id == modelId }
}
