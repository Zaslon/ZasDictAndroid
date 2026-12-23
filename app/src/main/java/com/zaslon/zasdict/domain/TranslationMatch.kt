package com.zaslon.zasdict.domain

/** 単語を選ぶダイアログで、訳語から探すときの照合。 */
object TranslationMatch {

    /**
     * 訳語 1 行の [forms] が [query] にどれだけ近いか。小さいほど近く、0 = 一致、1 = 前方一致、2 = 部分一致。当たらなければ null。
     * 先頭のタグ【】は訳語の文字ではないので除いて比べる。残すと、タグの付いた訳語が前方一致にならない。
     */
    fun rank(forms: List<String>, query: String): Int? {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return null
        return TranslationTags.split(forms).second.mapNotNull { form ->
            val f = form.lowercase()
            when {
                f == q -> 0
                f.startsWith(q) -> 1
                q in f -> 2
                else -> null
            }
        }.minOrNull()
    }
}
