package com.reianix.reianix_local.player

import com.reianix.reianix_local.data.translation.ReiAnixTranslationLanguages
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlayerSubtitleTranslationTest {
    @Test
    fun srtAndWebVttKeepOnlyDialogueText() {
        val source = "1\r\n00:00:01,000 --> 00:00:02,000\r\nHello!\r\n\r\n2\r\n00:00:03,000 --> 00:00:04,000\r\n<i>Good morning.</i>\r\n"
        assertEquals(listOf("Hello!", "Good morning."),
            SubtitleTranslationText.sidecarTexts(source, "application/x-subrip"))
        val vtt = "WEBVTT\n\n00:00:01.000 --> 00:00:02.000 align:start\nHello!\n"
        assertEquals(listOf("Hello!"), SubtitleTranslationText.sidecarTexts(vtt, "text/vtt"))
    }

    @Test
    fun assDialogueKeepsCommasAndBreaksWithoutStyleCommands() {
        val source = "[Events]\nFormat: Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text\n" +
            "Dialogue: 0,0:00:01.00,0:00:02.00,Default,,0,0,0,,{\\i1}Hi, friend!\\NWelcome.\n"
        assertEquals(listOf("Hi, friend!\nWelcome."), SubtitleTranslationText.sidecarTexts(source, "text/x-ssa"))
    }

    @Test
    fun mp4TextPacketUsesDeclaredTextLength() {
        val bytes = byteArrayOf(0, 2, 72, 105, 0, 0)
        assertEquals("Hi", SubtitleTranslationText.sampleText(bytes, "text/3gpp"))
        assertNull(SubtitleTranslationText.sampleText(byteArrayOf(0, 20, 72), "text/3gpp"))
    }

    @Test
    fun appAndTrackLanguageCodesMatch() {
        assertEquals("pt", ReiAnixTranslationLanguages.normalize("pt-BR"))
        assertEquals("pt", ReiAnixTranslationLanguages.normalize("por"))
        assertEquals("en", ReiAnixTranslationLanguages.normalize("eng"))
        assertEquals("zh", ReiAnixTranslationLanguages.normalize("zh-Hans"))
        assertEquals("tl", ReiAnixTranslationLanguages.normalize("fil"))
        assertEquals("no", ReiAnixTranslationLanguages.normalize("nb"))
        assertNull(ReiAnixTranslationLanguages.normalize("und"))
    }
}
