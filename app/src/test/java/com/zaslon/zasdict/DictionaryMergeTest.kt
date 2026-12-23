package com.zaslon.zasdict

import com.zaslon.zasdict.data.ChangelogMerge
import com.zaslon.zasdict.data.DictionaryMerge
import com.zaslon.zasdict.data.MergeChoice
import com.zaslon.zasdict.data.MergeChoice.BOTH
import com.zaslon.zasdict.data.MergeChoice.LOCAL
import com.zaslon.zasdict.data.MergeChoice.REMOTE
import com.zaslon.zasdict.data.MergeCounts
import com.zaslon.zasdict.data.MergeResult
import com.zaslon.zasdict.ui.ConflictText
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** ZasDictWin の DictionaryMergeTests と同じ場面を確かめ、2 つのアプリの規則を揃える。 */
class DictionaryMergeTest {

    private fun word(id: Int, form: String, translation: String = "t", vararg relations: Triple<String, Int, String>) =
        JSONObject()
            .put("entry", JSONObject().put("id", id).put("form", form))
            .put("translations", JSONArray().put(JSONObject().put("title", "名詞").put("forms", JSONArray(translation.split(",")))))
            .put("tags", JSONArray())
            .put("relations", JSONArray().apply {
                relations.forEach { (title, target, f) ->
                    put(JSONObject().put("title", title).put("entry", JSONObject().put("id", target).put("form", f)))
                }
            })

    private fun example(id: Int, sentence: String, vararg words: Int) = JSONObject()
        .put("id", id).put("sentence", sentence)
        .put("words", JSONArray().apply { words.forEach { put(JSONObject().put("id", it)) } })
        .put("offer", JSONObject().put("catalog", "自作").put("number", id))

    private fun dict(vararg words: JSONObject) = JSONObject().put("words", JSONArray(words.toList()))

    private fun JSONObject.with(vararg examples: JSONObject) = put("examples", JSONArray(examples.toList()))

    private fun JSONArray.objects() = List(length()) { getJSONObject(it) }

    private fun MergeResult.words() = root.getJSONArray("words").objects()

    private fun MergeResult.find(id: Int) = words().single { it.getJSONObject("entry").getInt("id") == id }

    private fun MergeResult.forms() = words().joinToString(" ") {
        it.getJSONObject("entry").run { "${getInt("id")}:${getString("form")}" }
    }

    private fun relationsOf(word: JSONObject) = word.getJSONArray("relations").objects().joinToString(" ") {
        it.getString("title") + ":" + it.getJSONObject("entry").run { "${getInt("id")}:${getString("form")}" }
    }

    private fun translationOf(word: JSONObject) =
        word.getJSONArray("translations").getJSONObject(0).getJSONArray("forms").joinToString(",")

    private fun exampleWords(result: MergeResult, index: Int) = result.root.getJSONArray("examples").getJSONObject(index)
        .getJSONArray("words").objects().joinToString(",") { it.getInt("id").toString() }

    private fun DictionaryMerge.applyInitial() = apply(conflicts.map { it.initial!! })

    private fun DictionaryMerge.applyAll(choice: MergeChoice) = apply(conflicts.map { choice })

    @Test
    fun oneSidedChanges_areMergedWithoutConflict() {
        val merge = DictionaryMerge(
            dict(word(1, "a"), word(2, "b"), word(3, "c"), word(4, "d")),
            dict(word(1, "a", "L"), word(2, "b"), word(4, "d"), word(5, "e")),
            dict(word(1, "a"), word(2, "b", "R"), word(3, "c"), word(6, "f"))
        )
        assertTrue(merge.conflicts.isEmpty())
        val result = merge.applyInitial()
        assertEquals("1:a 2:b 6:f 5:e", result.forms())
        assertEquals("L", translationOf(result.find(1)))
        assertEquals("R", translationOf(result.find(2)))
        assertEquals(MergeCounts(1, 1, 1), result.incoming)
        assertEquals(MergeCounts(1, 1, 1), result.outgoing)
    }

    @Test
    fun extension_isTakenWithoutBase_butNeverRestoresRemovals() {
        val extended = DictionaryMerge(null, dict(word(1, "a", "x")), dict(word(1, "a", "x,y"), word(2, "b")))
        assertTrue(extended.conflicts.isEmpty())
        assertTrue(extended.applyInitial().outgoing.isZero)

        val removed = DictionaryMerge(dict(word(1, "a", "x,y")), dict(word(1, "a", "x")), dict(word(1, "a", "x,y,z")))
        assertEquals(listOf("translations"), removed.conflicts.single().fields)
    }

    @Test
    fun differentFieldsAndRelations_areCombined() {
        val merge = DictionaryMerge(
            dict(word(1, "a")),
            dict(word(1, "a", "L", Triple("類義語", 2, "b")), word(2, "b")),
            dict(word(1, "a", "t", Triple("対義語", 3, "c")).put("tags", JSONArray().put("tag")), word(3, "c"))
        )
        assertTrue(merge.conflicts.isEmpty())
        val word = merge.applyInitial().find(1)
        assertEquals("L", translationOf(word))
        assertEquals("tag", word.getJSONArray("tags").getString(0))
        assertEquals("対義語:3:c 類義語:2:b", relationsOf(word))
    }

    @Test
    fun formattingDifferencesBetweenApps_areNotChanges() {
        val base = word(1, "a")
        base.getJSONArray("translations").getJSONObject(0).put("rawForms", "raw")
        val remote = JSONObject(base.toString())
        remote.getJSONArray("translations").getJSONObject(0).put("forms", JSONArray().put("R"))

        val merge = DictionaryMerge(dict(base), dict(word(1, "a").put("contents", JSONArray())), dict(remote))

        assertTrue(merge.conflicts.isEmpty())
        val result = merge.applyInitial()
        assertEquals("R", translationOf(result.find(1)))
        assertEquals("raw", result.find(1).getJSONArray("translations").getJSONObject(0).getString("rawForms"))
        assertTrue(result.outgoing.isZero)
    }

    @Test
    fun renameAndDeletion_reachRelationsAddedOnTheOtherSide() {
        val result = DictionaryMerge(
            dict(word(1, "a"), word(2, "b")),
            dict(word(1, "a"), word(2, "b"), word(3, "c", "t", Triple("類義語", 1, "a"), Triple("類義語", 2, "b"))),
            dict(word(1, "renamed"))
        ).applyInitial()
        assertEquals("類義語:1:renamed", relationsOf(result.find(3)))
    }

    @Test
    fun duplicateIdsInOneDictionary_areNotDropped() {
        val merge = DictionaryMerge(null, dict(word(1, "a"), word(1, "b")), dict(word(1, "a"), word(1, "b"), word(2, "c")))
        assertEquals("1:a 1:b 2:c", merge.applyInitial().forms())
    }

    @Test
    fun bothChangedTheSameField_isResolvedByChoice_forThatFieldOnly() {
        val remote = word(1, "a", "R").put("contents", JSONArray().put(JSONObject().put("title", "語法").put("text", "note")))
        val merge = DictionaryMerge(dict(word(1, "a")), dict(word(1, "a", "L")), dict(remote))

        assertNull(merge.conflicts.single().initial)
        val local = merge.applyAll(LOCAL).find(1)
        assertEquals("L", translationOf(local))
        assertEquals("note", local.getJSONArray("contents").getJSONObject(0).getString("text"))
        assertEquals("R", translationOf(merge.applyAll(REMOTE).find(1)))
        assertEquals("1:a 2:a", merge.applyAll(BOTH).forms())
    }

    @Test
    fun deletedHereButChangedThere_asks() {
        val merge = DictionaryMerge(dict(word(1, "a"), word(2, "b")), dict(word(2, "b")), dict(word(1, "a", "R"), word(2, "b")))
        assertFalse(merge.conflicts.single().canKeepBoth)
        assertEquals("2:b", merge.applyAll(LOCAL).forms())
        assertEquals("1:a 2:b", merge.applyAll(REMOTE).forms())
    }

    @Test
    fun withoutBase_wordMissingOnGitHub_isListedAndKeptByDefault() {
        val merge = DictionaryMerge(null, dict(word(1, "a"), word(2, "b")), dict(word(1, "a")))
        assertEquals("1:a 2:b", merge.applyInitial().forms())
        assertEquals("1:a", merge.applyAll(REMOTE).forms())
    }

    @Test
    fun settings_conflictPerRootKey() {
        fun d(legend: String, pattern: String) = dict().put("legend", legend)
            .put("zpdicOnline", JSONObject().put("ignoredPattern", pattern))

        val merge = DictionaryMerge(d("b", "b"), d("L", "b"), d("R", "R"))
        assertEquals("legend", merge.conflicts.single().key)
        val root = merge.applyAll(LOCAL).root
        assertEquals("L", root.getString("legend"))
        assertEquals("R", root.getJSONObject("zpdicOnline").getString("ignoredPattern"))
    }

    /** 両側が id 10 に別の単語を足し、それぞれ単語 1・例文から参照している。 */
    private fun collision(withBase: Boolean) = DictionaryMerge(
        if (withBase) dict(word(1, "a"), word(9, "z")).with(example(1, "e", 1)) else null,
        dict(
            word(1, "a", "t", Triple("類義語", 10, "loc")), word(9, "z"),
            word(10, "loc", "L", Triple("類義語", 1, "a")), word(11, "loc2", "t", Triple("下位語", 10, "loc"))
        ).with(example(1, "e", 1), example(2, "el", 10)),
        dict(
            word(1, "a", "t", Triple("対義語", 10, "rem")), word(9, "z"), word(10, "rem", "R", Triple("対義語", 1, "a"))
        ).with(example(1, "e", 1, 10))
    )

    @Test
    fun idCollision_keepBoth_renumbersLocalAndItsReferences() {
        for (withBase in listOf(true, false)) {
            val merge = collision(withBase)
            val conflict = merge.conflicts.single { it.isIdCollision }
            assertEquals(BOTH, conflict.initial)
            assertEquals("loc / rem", ConflictText(conflict).heading)

            val result = merge.applyInitial()
            assertEquals(setOf("1:a", "9:z", "10:rem", "11:loc2", "12:loc"), result.forms().split(" ").toSet())
            assertEquals("対義語:10:rem 類義語:12:loc", relationsOf(result.find(1)))
            assertEquals("類義語:1:a", relationsOf(result.find(12)))
            assertEquals("対義語:1:a", relationsOf(result.find(10)))
            assertEquals("下位語:12:loc", relationsOf(result.find(11)))
            assertEquals("1,10", exampleWords(result, 0))
            assertEquals("12", exampleWords(result, 1))
        }
    }

    @Test
    fun idCollision_keepOneSide_dropsReferencesToTheOther() {
        val local = collision(true).applyAll(LOCAL)
        assertEquals("類義語:10:loc", relationsOf(local.find(1)))
        assertEquals("1", exampleWords(local, 0))

        val remote = collision(true).applyAll(REMOTE)
        assertEquals("対義語:10:rem", relationsOf(remote.find(1)))
        assertEquals("", relationsOf(remote.find(11)))
    }

    @Test
    fun keepBoth_forAWordRenamedOnBothSides_keepsOldReferencesOnBoth() {
        fun d(form: String) = dict(word(1, "a", "t", Triple("類義語", 2, form)), word(2, form, "t", Triple("類義語", 1, "a")))
        val result = DictionaryMerge(d("b"), d("x"), d("y")).applyAll(BOTH)
        assertEquals("類義語:2:y 類義語:3:x", relationsOf(result.find(1)))
        assertEquals("類義語:1:a", relationsOf(result.find(3)))
    }

    @Test
    fun severalCollisions_getDistinctIds_andSourcesAreUntouched() {
        val local = dict(word(1, "a", "t", Triple("類義語", 2, "b")), word(2, "b", "t", Triple("類義語", 1, "a")))
        val before = local.toString()
        val result = DictionaryMerge(dict(), local, dict(word(1, "c"), word(2, "d"))).applyInitial()
        assertEquals("1:c 2:d 3:a 4:b", result.forms())
        assertEquals("類義語:4:b", relationsOf(result.find(3)))
        assertEquals(before, local.toString())
    }

    @Test
    fun exampleIdCollision_renumbersSelfOfferToo() {
        val merge = DictionaryMerge(dict().with(), dict().with(example(1, "L")), dict().with(example(1, "R")))
        assertTrue(merge.conflicts.single().isIdCollision)
        val moved = merge.applyInitial().root.getJSONArray("examples").getJSONObject(1)
        assertEquals("L", moved.getString("sentence"))
        assertEquals(2, moved.getInt("id"))
        assertEquals(2, moved.getJSONObject("offer").getInt("number"))
    }

    @Test
    fun changelog_keepsAdditionsFromBothSides() {
        fun check(base: String?, local: String, remote: String, expected: String) =
            assertEquals(expected, ChangelogMerge.merge(base, local, remote))
        check("h\na\n", "h\na\nL\n", "h\na\nR\n", "h\na\nR\nL\n")
        check("h\na\n", "h\n", "h\na\nR\n", "h\nR\n")
        check(null, "h\na\nL\n", "h\na\nR\n", "h\na\nR\nL\n")
        check("h\n", "h\nx\n", "h\nx\n", "h\nx\n")
        check("h\n", "h\n", "h\r\n\"q\nq\"\r\n", "h\r\n\"q\nq\"\r\n")
        check("h\n\"q\nq\"\n", "h\n\"q\nq\"\nL\n", "h\n", "h\nL\n")
    }
}
