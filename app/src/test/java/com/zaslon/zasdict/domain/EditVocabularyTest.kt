package com.zaslon.zasdict.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EditVocabularyTest {

    @Test
    fun linesSupplyRelationsAndContentTypes() {
        val r = EditVocabulary.parse("上位語 = 下位語\n\n関連=関連\n上位語=重複は捨てる", "語法\n 文化 \n語法")
        val v = (r as EditVocabulary.Result.Ok).vocabulary
        assertEquals(mapOf("上位語" to "下位語", "関連" to "関連"), v.reciprocal)
        assertEquals(listOf("上位語", "関連"), v.relationTitles)
        assertEquals(listOf("語法", "文化"), v.contentTypes)
    }

    @Test
    fun defaultRoundTripsThroughText() {
        val d = EditVocabulary.DEFAULT
        assertEquals(EditVocabulary.Result.Ok(d), EditVocabulary.parse(d.relationText, d.contentTypeText))
    }

    @Test
    fun relationWithoutCounterpart_isRejected() {
        assertTrue(EditVocabulary.parse("類義語", "") is EditVocabulary.Result.Invalid)
        assertTrue(EditVocabulary.parse("=類義語", "") is EditVocabulary.Result.Invalid)
    }

    @Test
    fun noRelation_isRejected() {
        assertTrue(EditVocabulary.parse(" \n", "語法") is EditVocabulary.Result.Invalid)
    }

    @Test
    fun pronunciationAsContentType_isRejected() {
        assertTrue(EditVocabulary.parse("関連=関連", "語法\n発音記号") is EditVocabulary.Result.Invalid)
    }

    @Test
    fun unknownContentTitles_sortAfterListedOnes() {
        val v = EditVocabulary(mapOf("関連" to "関連"), listOf("語法", "語源"))
        assertEquals(listOf("語法", "語源", "メモ"), listOf("メモ", "語源", "語法").sortedBy { v.contentRank(it) })
    }
}
