package com.zaslon.zasdict.domain

/** 訳語に付けるタグ 1 つ。[name] が【】の中に書く文字。 */
data class LegendTag(val name: String, val meaning: String) {
    /** プルダウンの表示。「挨拶｜挨拶」のように意味が名前と同じなら名前だけにする。 */
    val label: String get() = if (meaning.isEmpty() || meaning == name) name else "$name — $meaning"
}

/**
 * 辞書の凡例（legend の Markdown）から拾う、編集画面のプルダウンの語彙。ZasDictWin の LegendVocabulary と同じ読み方。
 * 品詞は「## 品詞」の下にある「###」見出し、タグは先頭列の見出しが「タグ」の表の各行。
 * 凡例をこの形で書いていない辞書では空になり、品詞は [Const.VALID_POS] に戻る。
 */
data class LegendVocabulary(val partsOfSpeech: List<String>, val translationTags: List<LegendTag>) {
    companion object {
        const val POS_HEADING = "品詞"
        const val TAG_COLUMN = "タグ"

        val EMPTY = LegendVocabulary(emptyList(), emptyList())

        fun parse(markdown: String?): LegendVocabulary {
            val pos = mutableListOf<String>()
            val tags = mutableListOf<LegendTag>()
            var inPosSection = false
            for (node in MarkdownParser.parse(markdown)) {
                when {
                    node is MdHeading && node.level <= 2 ->
                        inPosSection = node.level == 2 && plain(node.inlines) == POS_HEADING
                    node is MdHeading && node.level == 3 && inPosSection ->
                        plain(node.inlines).takeIf { it.isNotEmpty() && it !in pos }?.let { pos.add(it) }
                    node is MdTable && node.head.isNotEmpty() && plain(node.head[0]) == TAG_COLUMN ->
                        for (row in node.body) {
                            val name = row.getOrNull(0)?.let(::plain) ?: ""
                            if (name.isEmpty() || tags.any { it.name == name }) continue
                            tags.add(LegendTag(name, row.getOrNull(1)?.let(::plain) ?: ""))
                        }
                }
            }
            return LegendVocabulary(pos, tags)
        }

        private fun plain(inlines: List<MdInline>): String = inlines.joinToString("") {
            when (it) {
                is MdText -> it.value
                is MdCodeSpan -> it.value
                is MdLink -> plain(it.children)
                is MdEm -> plain(it.children)
                is MdStrong -> plain(it.children)
                is MdStrike -> plain(it.children)
                else -> " "
            }
        }.trim()
    }
}

/**
 * 辞書では「【音】【俗】指揮者, コンダクター」のように、訳語のタグを最初の訳語の先頭に並べて書く。
 * 編集中はタグを分けて持ち、保存時に最初の訳語の先頭へ戻す。先頭以外の【】は訳語の文字なので触らない。
 */
object TranslationTags {
    private val leading = Regex("^(?:【[^】]*】)+")
    private val one = Regex("【([^】]*)】")

    /** forms を（タグ, タグを除いた forms）に分ける。タグだけだった最初の訳語は消える。 */
    fun split(forms: List<String>): Pair<List<String>, List<String>> {
        val m = forms.firstOrNull()?.let { leading.find(it) } ?: return emptyList<String>() to forms
        val tags = one.findAll(m.value).map { it.groupValues[1] }.toList()
        val first = forms[0].substring(m.value.length)
        return tags to (if (first.isEmpty()) forms.drop(1) else listOf(first) + forms.drop(1))
    }

    /** [split] の逆。訳語が無くタグだけの行は「【音】」だけの訳語 1 つにする。 */
    fun join(tags: List<String>, forms: List<String>): List<String> {
        val prefix = tags.joinToString("") { "【$it】" }
        if (prefix.isEmpty()) return forms
        return if (forms.isEmpty()) listOf(prefix) else listOf(prefix + forms[0]) + forms.drop(1)
    }
}
