package com.zaslon.zasdict.data

import com.zaslon.zasdict.domain.EditChoices
import com.zaslon.zasdict.domain.TagChoice
import org.json.JSONArray
import org.json.JSONObject

/**
 * OTM-JSON 辞書データの保持と操作。
 * JSONObject をそのまま保持することで、アプリが関知しないフィールド
 * （zpdicOnline, version, snoj 等）もロード→セーブで保全される。
 */
class DictionaryStore {

    var root: JSONObject = emptyDictionary()
        private set

    var isLoaded: Boolean = false
        private set

    /** 別の辞書や読み直した辞書に古い変更を当てないよう、辞書を差し替えるたびに空にする。 */
    val editHistory = EditHistory()

    private fun emptyDictionary(): JSONObject =
        JSONObject().put("words", JSONArray())

    fun loadFromString(text: String, keepEditHistory: Boolean = false) {
        val obj = JSONObject(text)
        if (!obj.has("words")) {
            throw IllegalArgumentException("OTM-JSON 形式ではありません（words がありません）")
        }
        root = obj
        isLoaded = true
        if (!keepEditHistory) editHistory.clear()
    }

    fun clear() {
        root = emptyDictionary()
        isLoaded = false
        editHistory.clear()
    }

    /** 保存用の文字列。元実装と同様にコンパクト形式（separators=(",", ":")相当）で出力 */
    fun toJsonString(): String = root.toString()

    val words: JSONArray
        get() {
            if (root.optJSONArray("words") == null) {
                root.put("words", JSONArray())
            }
            return root.getJSONArray("words")
        }

    fun wordCount(): Int = words.length()

    fun wordList(): List<JSONObject> {
        val list = ArrayList<JSONObject>(words.length())
        for (i in 0 until words.length()) {
            words.optJSONObject(i)?.let { list.add(it) }
        }
        return list
    }

    fun findById(id: Int): JSONObject? {
        for (i in 0 until words.length()) {
            val w = words.optJSONObject(i) ?: continue
            if (w.optJSONObject("entry")?.optInt("id", -1) == id) return w
        }
        return null
    }

    fun maxId(): Int {
        var max = 0
        for (i in 0 until words.length()) {
            val id = words.optJSONObject(i)?.optJSONObject("entry")?.optInt("id", 0) ?: 0
            if (id > max) max = id
        }
        return max
    }

    fun addWord(word: JSONObject) {
        words.put(word)
    }

    fun removeWordById(id: Int): Boolean {
        for (i in 0 until words.length()) {
            val w = words.optJSONObject(i) ?: continue
            if (w.optJSONObject("entry")?.optInt("id", -1) == id) {
                words.remove(i)
                return true
            }
        }
        return false
    }

    /** [ids] の単語の JSON 文字列。無い単語は null。 */
    fun snapshotWords(ids: Set<Int>): Map<Int, String?> {
        val found = HashMap<Int, String>()
        for (w in wordList()) {
            val id = idOf(w)
            if (id in ids && id !in found) found[id] = w.toString()
        }
        return ids.associateWith { found[it] }
    }

    /**
     * [from] の状態の単語を [to] の状態に替える。null は単語が無いことを表す。
     * 今の内容が [from] と違えば、間に入った別の変更を消してしまうため、何もせず false を返す。
     */
    fun swapWords(from: Map<Int, String?>, to: Map<Int, String?>): Boolean {
        if (snapshotWords(from.keys) != from) return false
        for ((id, json) in to) {
            if (json == null) {
                removeWordById(id)
                continue
            }
            val word = JSONObject(json)
            val index = (0 until words.length()).firstOrNull { i -> words.optJSONObject(i)?.let { idOf(it) } == id }
            if (index == null) words.put(word) else words.put(index, word)
        }
        return true
    }

    // ------------------------------------------------------------------
    // 例文操作
    // ------------------------------------------------------------------

    val examples: JSONArray
        get() {
            if (root.optJSONArray("examples") == null) {
                root.put("examples", JSONArray())
            }
            return root.getJSONArray("examples")
        }

    fun exampleList(): List<JSONObject> {
        val arr = examples
        val list = ArrayList<JSONObject>(arr.length())
        for (i in 0 until arr.length()) arr.optJSONObject(i)?.let { list.add(it) }
        return list
    }

    fun maxExampleId(): Int {
        val arr = examples
        var max = 0
        for (i in 0 until arr.length()) {
            val id = arr.optJSONObject(i)?.optInt("id", 0) ?: 0
            if (id > max) max = id
        }
        return max
    }

    fun maxSelfOfferNumber(): Int {
        val arr = examples
        var max = 0
        for (i in 0 until arr.length()) {
            val offer = arr.optJSONObject(i)?.optJSONObject("offer") ?: continue
            if (offer.optString("catalog") == com.zaslon.zasdict.domain.Const.EXAMPLE_CATALOG_SELF) {
                val n = offer.optInt("number", 0)
                if (n > max) max = n
            }
        }
        return max
    }

    fun addExample(example: JSONObject) {
        examples.put(example)
    }

    fun updateExample(id: Int, updated: JSONObject): Boolean {
        val arr = examples
        for (i in 0 until arr.length()) {
            val e = arr.optJSONObject(i) ?: continue
            if (e.optInt("id", -1) == id) {
                arr.put(i, updated)
                return true
            }
        }
        return false
    }

    fun removeExampleById(id: Int): Boolean {
        val arr = examples
        for (i in 0 until arr.length()) {
            val e = arr.optJSONObject(i) ?: continue
            if (e.optInt("id", -1) == id) {
                arr.remove(i)
                return true
            }
        }
        return false
    }

    // ------------------------------------------------------------------
    // zpdicOnline（辞書依存設定）
    // ------------------------------------------------------------------

    fun getPunctuations(): List<String> {
        val arr = root.optJSONObject("zpdicOnline")?.optJSONArray("punctuations") ?: return listOf("、", ",")
        return (0 until arr.length()).mapNotNull { arr.optString(it, null) }
    }

    fun getIgnoredPattern(): String =
        root.optJSONObject("zpdicOnline")?.optString("ignoredPattern", "") ?: ""

    fun setZpdicSettings(punctuations: List<String>, ignoredPattern: String) {
        val zpdic = root.optJSONObject("zpdicOnline") ?: JSONObject().also { root.put("zpdicOnline", it) }
        zpdic.put("punctuations", JSONArray(punctuations))
        zpdic.put("ignoredPattern", ignoredPattern)
    }

    // ------------------------------------------------------------------
    // zasDict（編集画面の選択肢）
    // ------------------------------------------------------------------

    fun getEditChoices(): EditChoices {
        val z = root.optJSONObject(EditChoices.KEY) ?: return EditChoices.EMPTY
        val pos = z.optJSONArray(EditChoices.POS_KEY)?.let { a ->
            (0 until a.length()).mapNotNull { a.optString(it, "").trim().takeIf(String::isNotEmpty) }.distinct()
        } ?: emptyList()
        val tags = mutableListOf<TagChoice>()
        z.optJSONArray(EditChoices.TAGS_KEY)?.let { a ->
            for (i in 0 until a.length()) {
                val o = a.optJSONObject(i) ?: continue
                val name = o.optString("name", "").trim()
                if (name.isEmpty() || tags.any { it.name == name }) continue
                tags.add(TagChoice(name, o.optString("meaning", "").trim()))
            }
        }
        return EditChoices(pos, tags)
    }

    /** 空の一覧はキーごと外す。zasDict の中に他のキーがあれば残す。 */
    fun setEditChoices(choices: EditChoices) {
        val z = root.optJSONObject(EditChoices.KEY) ?: JSONObject()
        if (choices.partsOfSpeech.isEmpty()) z.remove(EditChoices.POS_KEY)
        else z.put(EditChoices.POS_KEY, JSONArray(choices.partsOfSpeech))
        if (choices.translationTags.isEmpty()) z.remove(EditChoices.TAGS_KEY)
        else z.put(EditChoices.TAGS_KEY, JSONArray(choices.translationTags.map {
            JSONObject().put("name", it.name).put("meaning", it.meaning)
        }))
        if (z.length() == 0) root.remove(EditChoices.KEY) else root.put(EditChoices.KEY, z)
    }

    // ------------------------------------------------------------------
    // legend（凡例）
    // ------------------------------------------------------------------

    /** legend の生の値。通常は Markdown 文字列だが、他ツールが構造化 JSON を入れている辞書もある。無ければ null。 */
    fun legend(): Any? = root.opt("legend")?.takeIf { it != JSONObject.NULL }

    fun setLegend(value: Any) {
        root.put("legend", value)
    }

    companion object {
        // ------------------------------------------------------------------
        // 単語(JSONObject)アクセサ
        // ------------------------------------------------------------------

        fun idOf(word: JSONObject): Int =
            word.optJSONObject("entry")?.optInt("id", -1) ?: -1

        fun formOf(word: JSONObject): String =
            word.optJSONObject("entry")?.optString("form", "") ?: ""

        /** [(title, [forms])] */
        fun translationsOf(word: JSONObject): List<Pair<String, List<String>>> {
            val arr = word.optJSONArray("translations") ?: return emptyList()
            return (0 until arr.length()).mapNotNull { i ->
                val t = arr.optJSONObject(i) ?: return@mapNotNull null
                val forms = t.optJSONArray("forms")?.let { fa ->
                    (0 until fa.length()).mapNotNull { fa.optString(it, null) }
                } ?: emptyList()
                Pair(t.optString("title", ""), forms)
            }
        }

        /** [(title, text)] */
        fun contentsOf(word: JSONObject): List<Pair<String, String>> {
            val arr = word.optJSONArray("contents") ?: return emptyList()
            return (0 until arr.length()).mapNotNull { i ->
                val c = arr.optJSONObject(i) ?: return@mapNotNull null
                Pair(c.optString("title", ""), c.optString("text", ""))
            }
        }

        /** [(title, targetId, targetForm)] */
        fun relationsOf(word: JSONObject): List<Triple<String, Int, String>> {
            val arr = word.optJSONArray("relations") ?: return emptyList()
            return (0 until arr.length()).mapNotNull { i ->
                val r = arr.optJSONObject(i) ?: return@mapNotNull null
                val entry = r.optJSONObject("entry")
                Triple(
                    r.optString("title", ""),
                    entry?.optInt("id", -1) ?: -1,
                    entry?.optString("form", "") ?: ""
                )
            }
        }

        fun tagsOf(word: JSONObject): List<String> {
            val arr = word.optJSONArray("tags") ?: return emptyList()
            return (0 until arr.length()).mapNotNull { arr.optString(it, null) }
        }

        /** [(title, form)] */
        fun variationsOf(word: JSONObject): List<Pair<String, String>> {
            val arr = word.optJSONArray("variations") ?: return emptyList()
            return (0 until arr.length()).mapNotNull { i ->
                val v = arr.optJSONObject(i) ?: return@mapNotNull null
                Pair(v.optString("title", ""), v.optString("form", ""))
            }
        }

        /** 発音記号（contents の title=発音記号） */
        fun pronunciationOf(word: JSONObject): String? {
            for ((title, text) in contentsOf(word)) {
                if (title == com.zaslon.zasdict.domain.Const.PRONUNCIATION_TITLE && text.isNotEmpty()) {
                    return text
                }
            }
            return null
        }
    }
}
