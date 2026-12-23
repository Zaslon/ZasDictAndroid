package com.zaslon.zasdict

import com.zaslon.zasdict.data.ChangelogEntry
import com.zaslon.zasdict.data.ChangelogStore
import org.junit.Assert.assertEquals
import org.junit.Test

class ChangelogCsvTest {

    private val header = ChangelogStore.HEADER

    private fun entry(form: String, details: String = "") = ChangelogEntry("2026-12-23", "CHANGE", form, details)

    @Test
    fun append_createsHeaderWhenEmpty() {
        assertEquals("$header\n2026-12-23,CHANGE,a,\n", ChangelogStore.applyChanges("", listOf(entry("a")), emptyList()))
    }

    @Test
    fun removal_dropsOnlyLastMatchAndKeepsOtherRows() {
        val csv = "$header\n2026-12-23,CHANGE,a,\n手書きの行\n2026-12-23,CHANGE,a,\n2026-12-23,CHANGE,b,\n"
        assertEquals(
            "$header\n2026-12-23,CHANGE,a,\n手書きの行\n2026-12-23,CHANGE,b,\n",
            ChangelogStore.applyChanges(csv, emptyList(), listOf(entry("a")))
        )
    }

    @Test
    fun removal_matchesQuotedRowAndCrlf() {
        val csv = "$header\r\n2026-12-23,CHANGE,\"a,b\",旧: c\r\n"
        assertEquals("$header\r\n", ChangelogStore.applyChanges(csv, emptyList(), listOf(entry("a,b", "旧: c"))))
    }

    @Test
    fun removal_cancelsEntryAppendedTogether() {
        val e = entry("a")
        assertEquals("$header\n", ChangelogStore.applyChanges("", listOf(e), listOf(e)))
    }
}
