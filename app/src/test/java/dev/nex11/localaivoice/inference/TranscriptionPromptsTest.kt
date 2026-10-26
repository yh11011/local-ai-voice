package dev.nex11.localaivoice.inference

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TranscriptionPromptsTest {
    @Test
    fun detectsKnownNoSpeechPlaceholders() {
        assertTrue(TranscriptionPrompts.isNoSpeechPlaceholder(""))
        assertTrue(TranscriptionPrompts.isNoSpeechPlaceholder("   "))
        assertTrue(TranscriptionPrompts.isNoSpeechPlaceholder("沒有任何可理解的說話內容。"))
        assertTrue(TranscriptionPrompts.isNoSpeechPlaceholder("沒有可理解的說話內容"))
        assertFalse(TranscriptionPrompts.isNoSpeechPlaceholder("我今天九點到。"))
    }

    @Test
    fun promptsEnforceTraditionalChineseAndDictationGuard() {
        val raw = TranscriptionPrompts.forMode(TranscriptionMode.RAW)
        val smart = TranscriptionPrompts.forMode(TranscriptionMode.SMART)
        assertTrue(raw.contains("臺灣繁體中文"))
        assertTrue(smart.contains("臺灣繁體中文"))
        assertTrue(smart.contains("Do not answer the speaker"))
    }
}
