package com.zaslon.zasdict.data

/**
 * 更新履歴 CSV の統合。追記だけで育つファイルなので、行の集まりとして両側の追記を合わせ、競合は起こさない。
 * ZasDictWin の ChangelogMerge.cs と同じ規則にすること。
 */
object ChangelogMerge {

    /** @return 統合した全文。GitHub 側に足すものも除くものも無ければ [remote] そのもの。 */
    fun merge(base: String?, local: String, remote: String): String {
        val b = records(base ?: "")
        val l = records(local)
        val r = records(remote)
        val added = subtract(subtract(l, b), subtract(r, b))
        // 端末で「元に戻す」をして取り下げた行。
        val withdrawn = subtract(b, l)
        val kept = subtract(r, withdrawn)
        if (added.isEmpty() && kept.size == r.size) return remote
        return (kept + added).joinToString("") { it + "\n" }
    }

    /** 書式（改行コード・末尾の改行）の違いを除いて同じか。 */
    fun same(a: String, b: String): Boolean = records(a) == records(b)

    /** 同じ行が複数あり得る（同じ日に同じ語を 2 度消すなど）ので、個数まで見て差し引く。 */
    private fun subtract(from: List<String>, what: List<String>): List<String> {
        val rest = what.groupingBy { it }.eachCount().toMutableMap()
        return from.filter {
            val n = rest[it] ?: 0
            if (n > 0) rest[it] = n - 1
            n == 0
        }
    }

    /** 引用符の中の改行では区切らない。 */
    private fun records(text: String): List<String> {
        val records = mutableListOf<String>()
        val current = StringBuilder()
        var quoted = false
        for (c in text.removePrefix("\uFEFF").replace("\r\n", "\n")) {
            if (c == '"') quoted = !quoted
            if (c == '\n' && !quoted) {
                if (current.isNotEmpty()) records.add(current.toString())
                current.clear()
            } else {
                current.append(c)
            }
        }
        if (current.isNotEmpty()) records.add(current.toString())
        return records
    }
}
