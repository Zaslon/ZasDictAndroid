package com.zaslon.zasdict.domain

/** 訳語に付けるタグ 1 つ。[name] が【】の中に書く文字。 */
data class TagChoice(val name: String, val meaning: String) {
    /** プルダウンの表示。「挨拶｜挨拶」のように意味が名前と同じなら名前だけにする。 */
    val label: String get() = if (meaning.isEmpty() || meaning == name) name else "$name — $meaning"
}

/**
 * 編集画面の品詞とタグのプルダウンに出す選択肢。辞書 JSON の最上位 [KEY] に持ち、ZasDictWin と同じ形で読み書きする。
 * 凡例から拾わないのは、凡例では上位分類（疑問詞）と下位分類（疑問名詞など）のどちらを選ばせるかを書き分けられないため。
 * 品詞が空の辞書では [Const.VALID_POS] を使う。タグが空の辞書ではタグを付ける入口を出さない。
 */
data class EditChoices(val partsOfSpeech: List<String>, val translationTags: List<TagChoice>) {

    /** 設定画面の入力欄に出す形。[parse] で読み戻せる。 */
    val posText: String get() = partsOfSpeech.joinToString("\n")
    val tagText: String get() = translationTags.joinToString("\n") { if (it.meaning.isEmpty()) it.name else "${it.name}=${it.meaning}" }

    companion object {
        const val KEY = "zasDict"
        const val POS_KEY = "partsOfSpeech"
        const val TAGS_KEY = "translationTags"

        val EMPTY = EditChoices(emptyList(), emptyList())

        /**
         * 設定画面の入力欄を読む。品詞は 1 行に 1 つ、タグは 1 行に「名前=意味」（意味は省略可）。
         * 空行と 2 度目以降の同じ名前は捨てる。読めない行があれば例外の代わりに理由の文を返す。
         */
        fun parse(posText: String, tagText: String): Result {
            val pos = lines(posText).distinct()
            val tags = mutableListOf<TagChoice>()
            for (line in lines(tagText)) {
                val name = line.substringBefore('=').trim()
                val meaning = line.substringAfter('=', "").trim()
                // 【】を含む名前は保存時に【名前】と書いたとき、どこまでがタグか読み戻せなくなる。
                if (name.isEmpty() || name.any { it == '【' || it == '】' })
                    return Result.Invalid("タグの名前が空か、【】を含んでいます: $line")
                if (tags.none { it.name == name }) tags.add(TagChoice(name, meaning))
            }
            return Result.Ok(EditChoices(pos, tags))
        }

        private fun lines(text: String) = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
    }

    sealed interface Result {
        data class Ok(val choices: EditChoices) : Result
        data class Invalid(val message: String) : Result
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
