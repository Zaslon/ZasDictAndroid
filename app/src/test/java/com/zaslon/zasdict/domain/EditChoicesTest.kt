package com.zaslon.zasdict.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EditChoicesTest {

    @Test
    fun linesSupplyPartsOfSpeechAndTags() {
        val r = EditChoices.parse("名詞\n\n 疑問名詞 \n名詞", "音=音楽\n俗 = 俗語、口語\n挨拶\n音=重複は捨てる\n式=a=b")
        val v = (r as EditChoices.Result.Ok).choices
        assertEquals(listOf("名詞", "疑問名詞"), v.partsOfSpeech)
        assertEquals(listOf("音 — 音楽", "俗 — 俗語、口語", "挨拶", "式 — a=b"), v.translationTags.map { it.label })
    }

    @Test
    fun textRoundTripsThroughParse() {
        val v = EditChoices(listOf("名詞", "代名詞"), listOf(TagChoice("音", "音楽"), TagChoice("挨拶", "")))
        assertEquals(EditChoices.Result.Ok(v), EditChoices.parse(v.posText, v.tagText))
    }

    @Test
    fun emptyText_isEmpty() {
        assertEquals(EditChoices.Result.Ok(EditChoices.EMPTY), EditChoices.parse(" \n", ""))
    }

    @Test
    fun tagNameThatCannotBeReadBack_isRejected() {
        assertTrue(EditChoices.parse("", "【音】=音楽") is EditChoices.Result.Invalid)
        assertTrue(EditChoices.parse("", "=音楽") is EditChoices.Result.Invalid)
    }

    @Test
    fun leadingTags_splitAndRoundTripUnchanged() {
        val forms = listOf("【俗】【音】愛人", "妾", "【未知】は先頭でなければ訳語のまま")
        val (tags, rest) = TranslationTags.split(forms)
        assertEquals(listOf("俗", "音"), tags)
        assertEquals(listOf("愛人", "妾", "【未知】は先頭でなければ訳語のまま"), rest)
        assertEquals(forms, TranslationTags.join(tags, rest))
    }

    @Test
    fun tagOnlyForm_isDroppedOnSplitAndRestoredOnJoin() {
        val (tags, rest) = TranslationTags.split(listOf("【音】"))
        assertEquals(listOf("音"), tags)
        assertTrue(rest.isEmpty())
        assertEquals(listOf("【音】"), TranslationTags.join(tags, rest))
    }

    @Test
    fun noTags_leavesFormsAlone() {
        assertEquals(emptyList<String>() to listOf("指揮者"), TranslationTags.split(listOf("指揮者")))
        assertEquals(listOf("【音】指揮者"), TranslationTags.join(listOf("音"), listOf("指揮者")))
        assertEquals(listOf("指揮者"), TranslationTags.join(emptyList(), listOf("指揮者")))
    }
}
