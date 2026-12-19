package com.zaslon.zasdict

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DraftTranslationTest {

    private val pos = listOf("名詞", "接中辞")

    @Test
    fun rowWithFormsOrTags_needsAPartOfSpeechFromTheList() {
        assertTrue(DraftTranslation(title = "", forms = "指揮者").lacksPos(pos))
        assertTrue(DraftTranslation(title = "助動詞", forms = "指揮者").lacksPos(pos))
        assertTrue(DraftTranslation(title = "", tags = listOf("音")).lacksPos(pos))
        assertFalse(DraftTranslation(title = "接中辞", forms = "指揮者").lacksPos(pos))
        assertFalse(DraftTranslation(title = " 名詞 ", tags = listOf("音")).lacksPos(pos))
    }

    @Test
    fun rowWithoutFormsOrTags_isDroppedSoItsPartOfSpeechIsNotChecked() {
        assertFalse(DraftTranslation(title = "", forms = " , 、").lacksPos(pos))
        assertFalse(DraftTranslation(title = "助動詞").lacksPos(pos))
    }
}
