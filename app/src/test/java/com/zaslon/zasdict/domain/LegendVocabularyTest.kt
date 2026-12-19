package com.zaslon.zasdict.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LegendVocabularyTest {

    private val legend = """
        # 凡例
        ## 品詞
        ### 名詞
        物体や概念を示す語。
        ### 接中辞
        ## 訳語
        | タグ | 意味 |
        | --- | --- |
        | 音 | 音楽 |
        | 俗 | 俗語、口語 |
        | 挨拶 | 挨拶 |
        ### 【前置】
        品詞の見出しではない。
    """.trimIndent()

    @Test
    fun legendSuppliesPartsOfSpeechAndTags() {
        val v = LegendVocabulary.parse(legend)
        assertEquals(listOf("名詞", "接中辞"), v.partsOfSpeech)
        assertEquals(listOf("音 — 音楽", "俗 — 俗語、口語", "挨拶"), v.translationTags.map { it.label })
    }

    @Test
    fun legendWithoutTheSections_isEmpty() {
        assertEquals(LegendVocabulary.EMPTY, LegendVocabulary.parse("# 凡例\n本文だけ"))
        assertEquals(LegendVocabulary.EMPTY, LegendVocabulary.parse(null))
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
