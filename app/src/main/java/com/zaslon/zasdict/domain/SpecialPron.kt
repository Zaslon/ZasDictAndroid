package com.zaslon.zasdict.domain

/**
 * 「特殊発音」タグは、綴りから発音を導けない語に付ける印。発音記号の欄の有無と食い違わないよう、
 * 単語を登録するたびに欄の中身から付け外しする（ZasDictWin と同じ）。手で付けたタグも、発音記号が空なら外れる。
 */
object SpecialPron {
    const val TAG = "特殊発音"

    fun sync(tags: List<String>, hasPronunciation: Boolean): List<String> = when {
        !hasPronunciation -> tags.filter { it != TAG }
        TAG in tags -> tags
        else -> tags + TAG
    }
}
