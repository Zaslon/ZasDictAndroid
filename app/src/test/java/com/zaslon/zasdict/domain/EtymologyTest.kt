package com.zaslon.zasdict.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

// ZasDictWin の EtymologyTests と同じ例で、両版の判定が揃っていることを確かめる。
class EtymologyTest {

    /** <…> がイジェール文字で描く範囲、[…] がそれ以外。 */
    private fun show(text: String) =
        Etymology.split(text).joinToString(" ") { if (it.isIdyerin) "<${it.text}>" else "[${it.text}]" }

    @Test
    fun empty_hasNoSegments() {
        assertTrue(Etymology.split(null).isEmpty())
        assertTrue(Etymology.split("").isEmpty())
    }

    @Test
    fun documentedForms() {
        assertEquals("<dos> [+] <icen>", show("dos+icen"))
        assertEquals("[cal/] <mo> [+] <aker>", show("cal/mo+aker"))
        assertEquals("[*] <nes> [+] <for> [|足の重ねる所]", show("*nes+for|足の重ねる所"))
        assertEquals("[ru:Кобальт]", show("ru:Кобальт"))
        assertEquals("[a:>i.t:]", show("a:>i.t:"))
        assertEquals("<nudi> [>]", show("nudi>"))
    }

    @Test
    fun languageCode_decidesTheScript() {
        assertEquals("[i:] <sAna>", show("i:sAna"))
        assertEquals("[i.s:] <ab>", show("i.s:ab"))
        assertEquals("[i.r:] <ab>", show("i.r:ab"))
        assertEquals("[en:apple]", show("en:apple"))
        assertEquals("[ix:apple]", show("ix:apple"))
    }

    @Test
    fun longPrefix_isNotALanguageCode() = assertEquals("<abcde> [:] <xyz>", show("abcde:xyz"))

    @Test
    fun nonAsciiCreator_isNotStripped() = assertEquals("[かりぐら/] <mo>", show("かりぐら/mo"))

    @Test
    fun quotesAndKana_stayInPlainScript() = assertEquals("[「] <ab> [」]", show("「ab」"))

    @Test
    fun segments_concatenateBackToInput_andAlternate() {
        for (text in listOf("dos+icen", "cal/mo+aker>|原義>|変化後", "ru:Кобальт+i:ab|意味", "++>>")) {
            val segments = Etymology.split(text)
            assertEquals(text, segments.joinToString("") { it.text })
            segments.zipWithNext().forEach { (a, b) -> assertNotEquals(a.isIdyerin, b.isIdyerin) }
        }
    }
}
