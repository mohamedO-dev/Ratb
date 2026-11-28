package com.sabbeh.data.asr.nawah

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class NawahConfigTest {
    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun `a published config parses with its pinned decoder settings`() {
        val config = NawahConfig.parse(configFile())

        assertEquals("parakeet_tdt", config.modelType)
        assertEquals(16_000, config.sampleRate)
        assertEquals(0, config.blankId)
        assertEquals(4, config.vocabSize)
        assertEquals(384, config.jointDim)
        assertEquals(320, config.predHidden)
        assertEquals(2, config.predLayers)
        assertEquals(listOf(0, 1, 2, 3, 4), config.durations)
        assertEquals(128, config.features.numMelBins)
        assertEquals(4, config.idToToken.size)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `a different input scale is rejected`() {
        NawahConfig.parse(configFile(inputScale = 1f))
    }

    @Test(expected = IllegalArgumentException::class)
    fun `a different model type is rejected`() {
        NawahConfig.parse(configFile(modelType = "ctc"))
    }

    @Test(expected = IllegalArgumentException::class)
    fun `a different sample rate is rejected`() {
        NawahConfig.parse(configFile(sampleRate = 8_000))
    }

    @Test
    fun `the tokenizer reads the Hugging Face vocab and strips metaspace`() {
        val tokenizer = NawahTokenizer.load(tokenizerFile(), fallback = emptyList())

        assertEquals("مرحبا يا", tokenizer.decode(listOf(2, 0, 1, 3)))
        assertEquals("", tokenizer.decode(listOf(0, 1)))
        assertEquals("", tokenizer.decode(emptyList()))
    }

    @Test
    fun `a damaged tokenizer file falls back to the config vocabulary`() {
        val damaged = temp.newFile("tokenizer.json").apply { writeText("{not-json") }
        val tokenizer = NawahTokenizer.load(damaged, fallback = listOf("<blk>", "<unk>", "▁مرحبا"))

        assertEquals("مرحبا", tokenizer.decode(listOf(2)))
    }

    @Test(expected = IllegalArgumentException::class)
    fun `a tokenizer without any vocabulary is rejected`() {
        val empty = temp.newFile("empty.json").apply { writeText("{not-json") }
        NawahTokenizer.load(empty, fallback = emptyList())
    }

    @Test
    fun `the bundled fbank graph is a readable ONNX asset`() {
        val asset = File("src/main/assets/nawah/fbank.onnx")
        assertTrue(asset.isFile)
        assertTrue(asset.length() > 0)
    }

    private fun configFile(
        modelType: String = "parakeet_tdt",
        sampleRate: Int = 16_000,
        inputScale: Float = 32_768f
    ): File = temp.newFile("config.json").apply {
        writeText(
            """
            {
              "model_type": "$modelType",
              "sample_rate": $sampleRate,
              "features": {
                "type": "kaldi_fbank",
                "num_mel_bins": 128,
                "frame_length_ms": 25.0,
                "frame_shift_ms": 10.0,
                "window_type": "povey",
                "dither": 0.0,
                "snip_edges": false,
                "input_scale": $inputScale
              },
              "subsampling": 8,
              "blank_id": 0,
              "vocab_size": 4,
              "durations": [0, 1, 2, 3, 4],
              "joint_dim": 384,
              "pred_hidden": 320,
              "pred_layers": 2,
              "max_symbols_per_frame": 10,
              "id_to_token": ["<blk>", "<unk>", "▁مرحبا", "▁يا"]
            }
            """.trimIndent()
        )
    }

    private fun tokenizerFile(): File = temp.newFile("tokenizer_bpe1024.json").apply {
        writeText(
            """
            {
              "version": "1.0",
              "model": {
                "type": "BPE",
                "vocab": {"<blk>": 0, "<unk>": 1, "▁مرحبا": 2, "▁يا": 3}
              }
            }
            """.trimIndent()
        )
    }
}
