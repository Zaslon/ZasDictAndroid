package com.zaslon.zasdict.domain

/** 語源欄の 1 区間。[isIdyerin] が真ならイジェール文字で描く。 */
data class EtymologySegment(val text: String, val isIdyerin: Boolean)

/**
 * 語源欄の記法を解析して、イジェール文字で描く部分とそれ以外に切り分ける。ZasDictWin の Etymology.cs と同じ判定。
 *
 * 凡例が定める書式は `{造語者/言語略称:単語|意味}` だが、実データでは波括弧は使われず、次の形で書かれている。
 *
 * ```
 *   dos+icen              合成語。語源略称が無いのでどちらもイジェール語
 *   cal/mo+aker           造語者 cal（かりぐら）。語源略称は無いのでイジェール語
 *   *nes+for|足の重ねる所  * は廃用語、| 以降は和訳
 *   ru:Кобальт            外来語。ロシア語の綴りなのでイジェール文字にはしない
 *   a:>i.t:               アンコルシェ語からティタウィーニ方言へ
 * ```
 *
 * 言語略称が無いか i で始まる（i / i.a / i.t など）区間だけをイジェール語とみなす。
 */
object Etymology {

    private val separators = charArrayOf('+', '>')

    /**
     * 語源欄には和訳や引用符が紛れ込むことがあり、言語略称だけで区間ごと切り替えると仮名や記号まで
     * イジェール文字にしてしまう。綴りに使う文字の連なりだけに絞る。
     */
    private fun isIdyerinLetter(c: Char) = c in 'a'..'z' || c in 'A'..'Z' || c == '\'' || c == '-'

    /** 区間を連結すれば入力に戻る（1 文字も落とさない）。 */
    fun split(text: String?): List<EtymologySegment> {
        if (text.isNullOrEmpty()) return emptyList()
        val result = mutableListOf<EtymologySegment>()
        var pos = 0
        while (pos < text.length) {
            var end = text.indexOfAny(separators, pos)
            if (end < 0) end = text.length
            appendSegment(result, text, pos, end)
            if (end < text.length) append(result, text.substring(end, end + 1), false)
            pos = end + 1
        }
        return merge(result)
    }

    private fun appendSegment(result: MutableList<EtymologySegment>, text: String, start: Int, end: Int) {
        if (start >= end) return
        var pos = start

        val slash = indexOf(text, start, end, '/')
        if (slash >= 0 && isAsciiLetters(text, start, slash)) {
            append(result, text.substring(start, slash + 1), false)
            pos = slash + 1
        }

        var idyerin = true
        val colon = indexOf(text, pos, end, ':')
        if (colon >= 0 && isLanguageCode(text, pos, colon)) {
            idyerin = isIdyerinCode(text.substring(pos, colon))
            append(result, text.substring(pos, colon + 1), false)
            pos = colon + 1
        }

        val bar = indexOf(text, pos, end, '|')
        val etymonEnd = if (bar < 0) end else bar
        if (idyerin) appendIdyerin(result, text, pos, etymonEnd)
        else append(result, text.substring(pos, etymonEnd), false)
        if (bar >= 0) append(result, text.substring(bar, end), false)
    }

    private fun appendIdyerin(result: MutableList<EtymologySegment>, text: String, start: Int, end: Int) {
        var pos = start
        while (pos < end) {
            val letter = isIdyerinLetter(text[pos])
            var run = pos
            while (run < end && isIdyerinLetter(text[run]) == letter) run++
            append(result, text.substring(pos, run), letter)
            pos = run
        }
    }

    private fun append(result: MutableList<EtymologySegment>, text: String, idyerin: Boolean) {
        if (text.isNotEmpty()) result.add(EtymologySegment(text, idyerin))
    }

    private fun merge(segments: List<EtymologySegment>): List<EtymologySegment> {
        val merged = mutableListOf<EtymologySegment>()
        for (s in segments) {
            val last = merged.lastOrNull()
            if (last != null && last.isIdyerin == s.isIdyerin) merged[merged.size - 1] = last.copy(text = last.text + s.text)
            else merged.add(s)
        }
        return merged
    }

    private fun indexOf(text: String, start: Int, end: Int, c: Char): Int {
        val i = text.indexOf(c, start)
        return if (i in 0 until end) i else -1
    }

    private fun isAsciiLetter(c: Char) = c in 'a'..'z' || c in 'A'..'Z'

    private fun isAsciiLetters(text: String, start: Int, end: Int): Boolean =
        start < end && (start until end).all { isAsciiLetter(text[it]) }

    /** 言語略称は「英字（と .）だけの 4 文字以内の綴り」。i.a のような下位区分も 1 つの略称。 */
    private fun isLanguageCode(text: String, start: Int, end: Int): Boolean {
        if (start >= end || end - start > 4 || !isAsciiLetter(text[start])) return false
        return (start until end).all { isAsciiLetter(text[it]) || text[it] == '.' }
    }

    /** 凡例に無い i.r・i.o も実データにあるため、「i で始まり、続きが無いか . 区切り」なら同じ扱いにする。 */
    private fun isIdyerinCode(code: String): Boolean =
        code.isNotEmpty() && (code[0] == 'i' || code[0] == 'I') && (code.length == 1 || code[1] == '.')
}
