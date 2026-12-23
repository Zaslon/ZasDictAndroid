package com.zaslon.zasdict.data

import com.zaslon.zasdict.domain.Const
import org.json.JSONArray
import org.json.JSONObject

enum class MergeChoice { LOCAL, REMOTE, BOTH }

enum class MergeItemKind(internal val arrayName: String) { WORD("words"), EXAMPLE("examples"), SETTING("") }

/** 端末と GitHub で食い違い、どちらを採るか選ばないと決まらない 1 件。 */
class MergeConflict internal constructor(
    val kind: MergeItemKind,
    /** 単語・例文の id。[MergeItemKind.SETTING] では使わない。 */
    val id: Int,
    /** 同じ id が 1 つの辞書に重なっているときの何番目か。 */
    internal val occurrence: Int,
    /** [MergeItemKind.SETTING] のときの、辞書ルートのキー名。 */
    val key: String,
    /** それぞれの側の内容。無い（削除された）側は null。 */
    val local: Any?,
    val remote: Any?,
    /** 食い違っている項目（単語・例文の直下のキー名）。片側に無いときは空。 */
    val fields: List<String>,
    /** 同じ id に別の単語（例文）が割り当てられている。 */
    val isIdCollision: Boolean,
    /** 何も失わない選択があるときの初期値。null は利用者が選ぶまで決まらない。 */
    val initial: MergeChoice?
) {
    val canKeepBoth: Boolean get() = kind != MergeItemKind.SETTING && local != null && remote != null
}

data class MergeCounts(val added: Int, val changed: Int, val removed: Int) {
    val isZero: Boolean get() = added == 0 && changed == 0 && removed == 0
}

/** 統合した辞書。[incoming] は端末から見た変化、[outgoing] は GitHub から見た変化（次のコミットで送る分）。 */
class MergeResult(val root: JSONObject, val incoming: MergeCounts, val outgoing: MergeCounts)

/**
 * 辞書（OTM-JSON）の 3 方向の統合。最後に同期した版（base）と比べ、片側だけの変更はそのまま採り、
 * 両側の変更は、片方がもう片方の拡張（追記だけ）ならその拡張を採る。残りを [conflicts] に挙げる。
 * base が無いときは端末と GitHub だけを比べる。
 *
 * ZasDictWin の DictionaryMerge.cs と同じ規則にすること（端末によって統合の結果が変わらないように）。
 */
class DictionaryMerge(
    private val base: JSONObject?,
    private val local: JSONObject,
    private val remote: JSONObject
) {
    val conflicts: List<MergeConflict> =
        Run(base, local, remote, null, emptySet()).also { it.execute() }.conflicts

    /**
     * 選択に従って統合する。渡された辞書は書き換えない。
     * @param choices [conflicts] と同じ並びの選択
     */
    fun apply(choices: List<MergeChoice>): MergeResult {
        require(choices.size == conflicts.size) { "unresolved conflicts" }
        val b = base?.let { copyOf(it) as JSONObject }
        val l = copyOf(local) as JSONObject
        val r = copyOf(remote) as JSONObject
        val decided = conflicts.zip(choices)
        val settled = HashSet<Pair<MergeItemKind, ItemKey>>()

        for (kind in listOf(MergeItemKind.WORD, MergeItemKind.EXAMPLE)) {
            var nextId = listOfNotNull(b, l, r).flatMap { d -> itemsOf(d, kind).keys.map { it.id } }.maxOrZero() + 1
            for ((c, choice) in decided) {
                if (c.kind != kind || !(c.isIdCollision || choice == MergeChoice.BOTH)) continue
                val key = ItemKey(c.id, c.occurrence)
                val referenced = kind == MergeItemKind.WORD && c.occurrence == 0
                // 同じ id でも指している単語が側ごとに違う。base の参照はどちらのものとも言えないので、
                // 比較の材料から外す（残すと、片側で参照を外したと誤って読み取られて関連語が消える）。
                if (b != null) {
                    removeItem(b, kind, key)
                    if (referenced) rewriteReferences(b, c.id, null)
                }
                when (choice) {
                    MergeChoice.BOTH -> {
                        // 公開済みの GitHub 側の id は動かさず、端末の側を振り直す。
                        val newId = nextId++
                        setId(itemsOf(l, kind).getValue(key), kind, newId)
                        if (referenced) rewriteReferences(l, c.id, newId)
                        settled.add(kind to ItemKey(newId, 0))
                    }
                    MergeChoice.LOCAL -> {
                        removeItem(r, kind, key)
                        if (referenced) rewriteReferences(r, c.id, null)
                        settled.add(kind to key)
                    }
                    MergeChoice.REMOTE -> {
                        removeItem(l, kind, key)
                        if (referenced) rewriteReferences(l, c.id, null)
                    }
                }
            }
        }

        val root = Run(b, l, r, decided, settled).execute()
        return MergeResult(root, diff(local, root), diff(remote, root))
    }

    internal data class ItemKey(val id: Int, val occurrence: Int)

    // ------------------------------------------------------------------
    // 1 回分の統合
    // ------------------------------------------------------------------

    private class Run(
        private val b: JSONObject?,
        private val l: JSONObject,
        private val r: JSONObject,
        decided: List<Pair<MergeConflict, MergeChoice>>?,
        /** 端末にしか無くても、残すと決まっているもの。 */
        private val settled: Set<Pair<MergeItemKind, ItemKey>>
    ) {
        val conflicts = mutableListOf<MergeConflict>()

        private val itemChoices = decided.orEmpty().filter { it.first.kind != MergeItemKind.SETTING }
            .associate { (c, choice) -> (c.kind to ItemKey(c.id, c.occurrence)) to choice }
        private val settingChoices = decided.orEmpty().filter { it.first.kind == MergeItemKind.SETTING }
            .associate { (c, choice) -> c.key to choice }

        fun execute(): JSONObject {
            val words = mergeItems(MergeItemKind.WORD)
            val examples = mergeItems(MergeItemKind.EXAMPLE)
            fixRelations(words)

            // GitHub 側のキー順に合わせ、コミットの差分を小さくする。
            val root = JSONObject()
            for (key in keysOf(r, l)) {
                when (key) {
                    "words" -> root.put(key, JSONArray(words))
                    "examples" -> root.put(key, JSONArray(examples))
                    else -> mergeSetting(root, key)
                }
            }
            return root
        }

        private fun mergeSetting(root: JSONObject, key: String) {
            val field = FieldMerge(b != null, settingChoices[key])
            val merged = field.merge(b?.value(key), l.value(key), r.value(key))
            if (field.conflicted) {
                conflicts.add(
                    MergeConflict(
                        MergeItemKind.SETTING, 0, 0, key, copyOf(l.value(key)), copyOf(r.value(key)),
                        emptyList(), isIdCollision = false, initial = null
                    )
                )
            }
            if (merged != null) root.put(key, copyOf(merged))
        }

        private fun mergeItems(kind: MergeItemKind): List<JSONObject> {
            val bs = b?.let { itemsOf(it, kind) }.orEmpty()
            val ls = itemsOf(l, kind)
            val rs = itemsOf(r, kind)
            return (rs.keys + ls.keys).mapNotNull { key ->
                mergeItem(kind, key, bs[key], ls[key], rs[key])?.let { copyOf(it) as JSONObject }
            }
        }

        private fun mergeItem(kind: MergeItemKind, key: ItemKey, b: JSONObject?, l: JSONObject?, r: JSONObject?): JSONObject? {
            val choice = itemChoices[kind to key]

            fun report(fields: List<String>, collision: Boolean, initial: MergeChoice?): JSONObject? {
                conflicts.add(
                    MergeConflict(kind, key.id, key.occurrence, "", copyOf(l), copyOf(r), fields, collision, initial)
                )
                return if (choice == MergeChoice.LOCAL) l else r ?: l
            }

            if (l == null || r == null) {
                val only = l ?: r!!
                if (b == null) {
                    // 比べる相手の無い初回は、GitHub に無いのが端末で足したからなのか GitHub で消したからなのか分からない。
                    if (l == null || this.b != null || (kind to key) in settled) return only
                } else if (itemEquals(kind, only, b)) {
                    return null
                }
                return when (choice) {
                    MergeChoice.LOCAL -> l
                    MergeChoice.REMOTE -> r
                    else -> report(emptyList(), false, if (b == null) MergeChoice.LOCAL else null)
                }
            }

            val merged = JSONObject()
            val fields = mutableListOf<String>()
            for (name in keysOf(r, l)) {
                val field = FieldMerge(b != null, choice)
                mergeField(kind, name, b, l.value(name), r.value(name), field)?.let { merged.put(name, copyOf(it)) }
                if (field.conflicted) fields.add(name)
            }

            if (b == null && !valueEquals(titleOf(l, kind), titleOf(r, kind))) {
                val differing = keysOf(r, l).filter { !fieldEquals(kind, it, l.value(it), r.value(it)) }
                // 初回で見出しだけが違うなら、別の単語ではなく改名と見る。
                val titleField = if (kind == MergeItemKind.WORD) "entry" else "sentence"
                val renamed = this.b == null && differing.all { it == titleField }
                return report(differing, !renamed, if (renamed) null else MergeChoice.BOTH)
            }
            if (fields.isNotEmpty()) report(fields, false, null)
            return merged
        }

        private fun mergeField(
            kind: MergeItemKind, name: String, b: JSONObject?, l: Any?, r: Any?, field: FieldMerge
        ): Any? {
            if (fieldEquals(kind, name, l, r)) return r ?: l
            if (b != null && fieldEquals(kind, name, l, b.value(name))) return r
            if (b != null && fieldEquals(kind, name, r, b.value(name))) return l
            setKeyOf(kind, name)?.let { key ->
                return mergeSet(b?.value(name) as? JSONArray, l as? JSONArray, r as? JSONArray, key)
            }
            val pl = project(kind, name, l)
            val pr = project(kind, name, r)
            val merged = field.merge(project(kind, name, b?.value(name)), pl, pr)
            // 片側をそのまま採ったときは、比較のために落としたキーの残っている元の値を返す。
            return if (merged === pl) l else if (merged === pr) r else merged
        }

        /** 片側の改名・削除を、もう片側で足した関連語にも行き渡らせる。 */
        private fun fixRelations(words: List<JSONObject>) {
            fun forms(items: Collection<JSONObject>): Map<Int, String> = HashMap<Int, String>().apply {
                for (w in items) putIfAbsent(idOf(w, MergeItemKind.WORD), textOf(titleOf(w, MergeItemKind.WORD)))
            }

            val final = forms(words)
            val left = forms(itemsOf(l, MergeItemKind.WORD).values)
            val right = forms(itemsOf(r, MergeItemKind.WORD).values)
            for (word in words) {
                val relations = word.value("relations") as? JSONArray ?: continue
                for (i in relations.length() - 1 downTo 0) {
                    val entry = (relations.opt(i) as? JSONObject)?.value("entry") as? JSONObject ?: continue
                    val id = intOf(entry.value("id")) ?: continue
                    val lf = left[id]
                    val rf = right[id]
                    val form = final[id]
                    if (form == null) {
                        // どちらにも元から無い id への参照は、統合で生じたものではないので触らない。
                        if (lf != null || rf != null) relations.remove(i)
                    } else if ((lf != null && lf != form) || (rf != null && rf != form)) {
                        entry.put("form", form)
                    }
                }
            }
        }
    }

    /** 1 項目の統合。食い違う箇所は選んだ側（未選択なら GitHub）を採り、[conflicted] を立てる。 */
    private class FieldMerge(private val hasBase: Boolean, private val choice: MergeChoice?) {
        var conflicted = false
            private set

        fun merge(b: Any?, l: Any?, r: Any?): Any? {
            if (valueEquals(l, r)) return r ?: l
            if (hasBase && valueEquals(l, b)) return r
            if (hasBase && valueEquals(r, b)) return l
            // base にあったものを片側が消しているときは、拡張に見えても消したことを取り消してしまう。
            if (extends(r, l) && (!hasBase || extends(l, b))) return r
            if (extends(l, r) && (!hasBase || extends(r, b))) return l
            if (l is JSONObject && r is JSONObject) {
                val merged = JSONObject()
                for (key in keysOf(r, l)) {
                    merge((b as? JSONObject)?.value(key), l.value(key), r.value(key))?.let { merged.put(key, copyOf(it)) }
                }
                return merged
            }
            conflicted = true
            return if (choice == MergeChoice.LOCAL) l else r
        }
    }

    companion object {
        // ------------------------------------------------------------------
        // 並びを集合として扱う項目
        // ------------------------------------------------------------------

        private fun setKeyOf(kind: MergeItemKind, field: String): ((Any?) -> String)? = when {
            field == "tags" -> ::textOf
            kind == MergeItemKind.WORD && field == "relations" -> { n ->
                val o = n as? JSONObject
                textOf(o?.value("title")) + "\n" + textOf((o?.value("entry") as? JSONObject)?.value("id"))
            }
            kind == MergeItemKind.EXAMPLE && field == "words" -> { n -> textOf((n as? JSONObject)?.value("id")) }
            else -> null
        }

        private fun mergeSet(b: JSONArray?, l: JSONArray?, r: JSONArray?, key: (Any?) -> String): JSONArray {
            val inBase = b.items().map(key).toSet()
            val inLocal = l.items().map(key).toSet()
            val inRemote = r.items().map(key).toSet()
            val kept = r.items().filter { key(it) in inLocal || key(it) !in inBase } +
                l.items().filter { key(it) !in inRemote && key(it) !in inBase }
            return JSONArray().apply { kept.forEach { put(copyOf(it)) } }
        }

        // ------------------------------------------------------------------
        // 比較
        // ------------------------------------------------------------------

        private fun fieldEquals(kind: MergeItemKind, field: String, a: Any?, b: Any?): Boolean =
            valueEquals(a, b) || valueEquals(project(kind, field, a), project(kind, field, b))

        /**
         * 比べる部分だけを取り出す。ZasDictWin は保存時に、訳語などの中の知らないキーを落とし、例文の offer を補う。
         * そのまま比べると、編集していない単語まで変更したことになってしまう。
         */
        private fun project(kind: MergeItemKind, field: String, value: Any?): Any? {
            fun pick(o: JSONObject, vararg keys: String) =
                JSONObject().apply { for (k in keys) o.value(k)?.let { put(k, copyOf(it)) } }

            fun each(array: JSONArray, map: (JSONObject) -> JSONObject) =
                JSONArray().apply { array.items().forEach { put(if (it is JSONObject) map(it) else it) } }

            return when {
                kind == MergeItemKind.WORD && value is JSONArray -> when (field) {
                    "translations" -> each(value) { pick(it, "title", "forms") }
                    "contents" -> each(value) { pick(it, "title", "text") }
                    "variations" -> each(value) { pick(it, "title", "form") }
                    // 参照先の form は参照先の改名で一斉に変わる。改名は参照先の単語の側で扱う。
                    "relations" -> each(value) { o ->
                        pick(o, "title").apply { (o.value("entry") as? JSONObject)?.value("id")?.let { put("id", it) } }
                    }
                    else -> value
                }
                kind == MergeItemKind.EXAMPLE && field == "words" && value is JSONArray -> each(value) { pick(it, "id") }
                kind == MergeItemKind.EXAMPLE && field == "offer" && value is JSONObject ->
                    if (isEmpty(value.value("catalog")) && (intOf(value.value("number")) ?: 0) == 0) null
                    else pick(value, "catalog", "number")
                else -> value
            }
        }

        private fun itemEquals(kind: MergeItemKind, a: JSONObject, b: JSONObject): Boolean =
            keysOf(a, b).all { fieldEquals(kind, it, a.value(it), b.value(it)) }

        /** 空の値は、キーが無いのと同じに扱う（アプリによって空の配列を書いたり省いたりするため）。 */
        private fun isEmpty(v: Any?): Boolean = when (v) {
            null, JSONObject.NULL -> true
            is JSONArray -> v.length() == 0
            is JSONObject -> v.keys().asSequence().all { isEmpty(v.opt(it)) }
            is String -> v.isEmpty()
            else -> false
        }

        internal fun valueEquals(a: Any?, b: Any?): Boolean = when {
            isEmpty(a) || isEmpty(b) -> isEmpty(a) && isEmpty(b)
            a is JSONObject && b is JSONObject -> keysOf(a, b).all { valueEquals(a.value(it), b.value(it)) }
            a is JSONArray && b is JSONArray ->
                a.length() == b.length() && (0 until a.length()).all { valueEquals(a.opt(it), b.opt(it)) }
            a is JSONObject || a is JSONArray || b is JSONObject || b is JSONArray -> false
            else -> (a is String) == (b is String) && textOf(a) == textOf(b)
        }

        /** [a] が [b] の内容を全てそのまま含むか（足しただけか）。 */
        internal fun extends(a: Any?, b: Any?): Boolean = when {
            isEmpty(b) -> true
            a is JSONObject && b is JSONObject -> b.keys().asSequence().all { extends(a.value(it), b.value(it)) }
            a is JSONArray && b is JSONArray -> {
                var next = 0
                for (item in a.items()) {
                    if (next < b.length() && extends(item, b.opt(next))) next++
                }
                next == b.length()
            }
            else -> valueEquals(a, b)
        }

        private fun textOf(v: Any?): String = if (v == null || v == JSONObject.NULL) "" else v.toString()

        private fun intOf(v: Any?): Int? = (v as? Number)?.toInt()

        // ------------------------------------------------------------------
        // 単語・例文の出し入れ
        // ------------------------------------------------------------------

        private fun JSONObject.value(key: String): Any? = opt(key)?.takeIf { it != JSONObject.NULL }

        private fun JSONArray?.items(): List<Any?> = if (this == null) emptyList() else List(length()) { opt(it) }

        private fun List<Int>.maxOrZero(): Int = maxOrNull()?.coerceAtLeast(0) ?: 0

        private fun keysOf(first: JSONObject, second: JSONObject): Set<String> =
            LinkedHashSet<String>().apply { first.keys().forEach { add(it) }; second.keys().forEach { add(it) } }

        private fun copyOf(v: Any?): Any? = when (v) {
            is JSONObject -> JSONObject().apply { v.keys().forEach { put(it, copyOf(v.opt(it))) } }
            is JSONArray -> JSONArray().apply { v.items().forEach { put(copyOf(it)) } }
            else -> v
        }

        /** 「同じ単語（例文）か」を見分ける値。 */
        private fun titleOf(item: JSONObject, kind: MergeItemKind): Any? =
            if (kind == MergeItemKind.WORD) (item.value("entry") as? JSONObject)?.value("form") else item.value("sentence")

        private fun idOf(item: JSONObject, kind: MergeItemKind): Int =
            intOf(if (kind == MergeItemKind.WORD) (item.value("entry") as? JSONObject)?.value("id") else item.value("id")) ?: 0

        /** 登録順のまま id で引けるようにする。id の重なった壊れた辞書でも、統合で単語を落とさない。 */
        private fun itemsOf(root: JSONObject, kind: MergeItemKind): Map<ItemKey, JSONObject> {
            val items = LinkedHashMap<ItemKey, JSONObject>()
            val seen = HashMap<Int, Int>()
            for (item in root.optJSONArray(kind.arrayName).items()) {
                if (item !is JSONObject) continue
                val id = idOf(item, kind)
                val occurrence = seen[id] ?: 0
                seen[id] = occurrence + 1
                items[ItemKey(id, occurrence)] = item
            }
            return items
        }

        private fun removeItem(root: JSONObject, kind: MergeItemKind, key: ItemKey) {
            val item = itemsOf(root, kind)[key] ?: return
            val array = root.getJSONArray(kind.arrayName)
            array.remove((0 until array.length()).first { array.opt(it) === item })
        }

        private fun setId(item: JSONObject, kind: MergeItemKind, newId: Int) {
            if (kind == MergeItemKind.WORD) {
                item.getJSONObject("entry").put("id", newId)
                return
            }
            // 自作の例文は、出典の番号に例文自身の id を入れる決まり。
            val offer = item.value("offer") as? JSONObject
            if (offer != null && offer.value("catalog") == Const.EXAMPLE_CATALOG_SELF && intOf(offer.value("number")) == idOf(item, kind)) {
                offer.put("number", newId)
            }
            item.put("id", newId)
        }

        /** 単語 [id] への参照（関連語・例文の単語）を付け替える。[newId] が null なら外す。 */
        private fun rewriteReferences(root: JSONObject, id: Int, newId: Int?) {
            fun rewrite(references: JSONArray?, holder: (JSONObject) -> JSONObject?) {
                if (references == null) return
                for (i in references.length() - 1 downTo 0) {
                    val h = (references.opt(i) as? JSONObject)?.let(holder) ?: continue
                    if (intOf(h.value("id")) != id) continue
                    if (newId != null) h.put("id", newId) else references.remove(i)
                }
            }
            for (word in itemsOf(root, MergeItemKind.WORD).values) {
                rewrite(word.optJSONArray("relations")) { it.value("entry") as? JSONObject }
            }
            for (example in itemsOf(root, MergeItemKind.EXAMPLE).values) rewrite(example.optJSONArray("words")) { it }
        }

        private fun diff(from: JSONObject, to: JSONObject): MergeCounts {
            var added = 0
            var changed = 0
            var removed = 0
            for (kind in listOf(MergeItemKind.WORD, MergeItemKind.EXAMPLE)) {
                val a = itemsOf(from, kind)
                val b = itemsOf(to, kind)
                added += b.keys.count { it !in a }
                removed += a.keys.count { it !in b }
                changed += b.count { (key, item) -> a[key]?.let { !itemEquals(kind, it, item) } ?: false }
            }
            changed += keysOf(from, to).count { it != "words" && it != "examples" && !valueEquals(from.value(it), to.value(it)) }
            return MergeCounts(added, changed, removed)
        }
    }
}
