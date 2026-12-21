package com.zaslon.zasdict.domain

/**
 * 関係名とその対照、内容欄の種類。辞書ではなく端末に持つ（ZasDictWin の choices.json の Relations / ContentTypes に当たる）。
 * 発音記号は編集画面に専用の欄があるため、内容欄の種類には入れない。
 */
data class EditVocabulary(
    /** 関係名 → 相手側に入れる関係名。書いた順に関係のプルダウンへ並べるため、順序を保つ Map で持つ。 */
    val reciprocal: Map<String, String>,
    val contentTypes: List<String>
) {
    val relationTitles: List<String> get() = reciprocal.keys.toList()

    val relationText: String get() = reciprocal.entries.joinToString("\n") { "${it.key}=${it.value}" }
    val contentTypeText: String get() = contentTypes.joinToString("\n")

    /** 一覧に無い種類（他の版で書いた内容欄等）は末尾に、元の順で並べる。 */
    fun contentRank(title: String): Int = contentTypes.indexOf(title).let { if (it < 0) contentTypes.size else it }

    companion object {
        val DEFAULT = EditVocabulary(Const.RECIPROCAL_MAP, Const.CONTENT_TYPES)

        /**
         * 関係は 1 行に「関係名=相手側の関係名」、内容欄の種類は 1 行に 1 つ。空行と 2 度目以降の同じ名前は捨てる。
         * 対照の要らない関係は自分自身を書く（「関連=関連」）。
         */
        fun parse(relationText: String, contentTypeText: String): Result {
            val map = LinkedHashMap<String, String>()
            for (line in lines(relationText)) {
                val i = line.indexOf('=')
                val name = if (i < 0) "" else line.substring(0, i).trim()
                val counterpart = if (i < 0) "" else line.substring(i + 1).trim()
                if (name.isEmpty() || counterpart.isEmpty())
                    return Result.Invalid("関係は「関係名=相手側の関係名」と書いてください: $line")
                if (name !in map) map[name] = counterpart
            }
            if (map.isEmpty()) return Result.Invalid("関係を1つ以上書いてください")
            val types = lines(contentTypeText).distinct()
            if (Const.PRONUNCIATION_TITLE in types)
                return Result.Invalid("${Const.PRONUNCIATION_TITLE}は専用の欄があるため、内容欄の種類に入れられません")
            return Result.Ok(EditVocabulary(map, types))
        }

        private fun lines(text: String) = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
    }

    sealed interface Result {
        data class Ok(val vocabulary: EditVocabulary) : Result
        data class Invalid(val message: String) : Result
    }
}
