package com.zaslon.zasdict.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TranslationMatchTest {

    @Test
    fun rank_prefersCloserMatch() {
        assertEquals(0, TranslationMatch.rank(listOf("水辺", "水"), "水"))
        assertEquals(1, TranslationMatch.rank(listOf("飲み水", "水辺"), "水"))
        assertEquals(2, TranslationMatch.rank(listOf("飲み水"), "水"))
        assertNull(TranslationMatch.rank(listOf("火"), "水"))
    }

    @Test
    fun rank_ignoresLeadingTags() {
        assertEquals(0, TranslationMatch.rank(listOf("【音】【俗】指揮者"), "指揮者"))
        assertNull(TranslationMatch.rank(listOf("【音】指揮者"), "音"))
    }

    @Test
    fun rank_ignoresCaseAndSurroundingSpaces() {
        assertEquals(1, TranslationMatch.rank(listOf("Wikipedia"), " wiki "))
    }

    @Test
    fun rank_emptyQueryMatchesNothing() {
        assertNull(TranslationMatch.rank(listOf("水"), " "))
    }
}
