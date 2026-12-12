package dev.dshmobile.app.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceInputTest {
    @Test
    fun parseWireSeparatesCommitAndPartial() {
        val delta = TinyAsrNative.parseWire("Привет, мир.\u001Fкак дела")
        assertEquals("Привет, мир.", delta.committed)
        assertEquals("как дела", delta.partial)

        val onlyCommit = TinyAsrNative.parseWire("Готово.")
        assertEquals("Готово.", onlyCommit.committed)
        assertEquals("", onlyCommit.partial)

        val empty = TinyAsrNative.parseWire(null)
        assertEquals("", empty.committed)
        assertEquals("", empty.partial)
    }

    @Test
    fun appendDictatedTextJoinsAndBounds() {
        assertEquals("Запусти тесты.", appendDictatedText("", "  Запусти тесты. "))
        assertEquals("Привет Запусти тесты.", appendDictatedText("Привет", "Запусти тесты."))
        assertEquals("Привет\nЗапусти тесты.", appendDictatedText("Привет\n", "Запусти тесты."))

        val huge = "а".repeat(20_000) // 40,000 UTF-8 bytes
        val bounded = appendDictatedText("", huge, maxBytes = 100)
        assertTrue(bounded.toByteArray(Charsets.UTF_8).size <= 100)
        assertTrue(bounded.isNotEmpty())
    }

    @Test
    fun joinTranscriptPartsSkipsEmpty() {
        assertEquals("Один два", joinTranscriptParts("Один", "два"))
        assertEquals("Один", joinTranscriptParts("Один", "   "))
        assertEquals("два", joinTranscriptParts("", "два"))
    }

    @Test
    fun computeRmsLevelHandlesSilenceAndSignal() {
        assertEquals(0f, computeRmsLevel(ShortArray(160), 160), 0.0001f)
        val loud = ShortArray(160) { 12_000 }
        val level = computeRmsLevel(loud, 160)
        assertTrue(level in 0.5f..1.0f)
    }

    @Test
    fun modelStoreResolvesAaptStrippedAndGzippedAssets() {
        assertEquals(
            "en-ru-uk.tzf",
            TinyAsrModelStore.resolveAssetName(setOf("en-ru-uk.tzf", "silero_vad.onnx"), "en-ru-uk.tzf", "en-ru-uk.tzf.gz"),
        )
        assertEquals(
            "en-ru-uk.tzf.gz",
            TinyAsrModelStore.resolveAssetName(setOf("en-ru-uk.tzf.gz", "silero_vad.onnx.gz"), "en-ru-uk.tzf", "en-ru-uk.tzf.gz"),
        )
        assertEquals(
            null,
            TinyAsrModelStore.resolveAssetName(emptySet(), "en-ru-uk.tzf", "en-ru-uk.tzf.gz"),
        )

        val plainBytes = "TZF3-sample-payload".toByteArray(Charsets.UTF_8)
        val decodedPlain = TinyAsrModelStore.openMaybeGzip(plainBytes.inputStream()).use { it.readBytes() }
        assertEquals("TZF3-sample-payload", decodedPlain.toString(Charsets.UTF_8))

        val gzOut = java.io.ByteArrayOutputStream()
        java.util.zip.GZIPOutputStream(gzOut).use { it.write(plainBytes) }
        val decodedGz = TinyAsrModelStore.openMaybeGzip(gzOut.toByteArray().inputStream()).use { it.readBytes() }
        assertEquals("TZF3-sample-payload", decodedGz.toString(Charsets.UTF_8))
    }
}
