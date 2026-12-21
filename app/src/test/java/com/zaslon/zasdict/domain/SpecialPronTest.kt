package com.zaslon.zasdict.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class SpecialPronTest {

    @Test
    fun pronunciation_addsTagOnce() {
        assertEquals(listOf("俗", "特殊発音"), SpecialPron.sync(listOf("俗"), hasPronunciation = true))
        assertEquals(listOf("特殊発音", "俗"), SpecialPron.sync(listOf("特殊発音", "俗"), hasPronunciation = true))
    }

    @Test
    fun noPronunciation_removesTag() {
        assertEquals(listOf("俗"), SpecialPron.sync(listOf("特殊発音", "俗", "特殊発音"), hasPronunciation = false))
    }
}
