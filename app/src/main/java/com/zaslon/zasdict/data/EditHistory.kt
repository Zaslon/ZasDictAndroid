package com.zaslon.zasdict.data

/**
 * 単語の登録 1 回分の変更。[wordId] は登録した単語。[before] と [after] は、変わった単語の ID と単語の JSON 文字列（その時点で無ければ null）。
 * 対照関係や見出し語の変更は他の単語にも及ぶため、1 回の登録で複数の単語が入ることがある。
 */
class EditStep(
    val wordId: Int,
    val beforeForm: String?,
    val afterForm: String?,
    val before: Map<Int, String?>,
    val after: Map<Int, String?>
) {
    /** この変更が更新履歴に残した記録。まだ書き出されていなければ、取り消すときに記録ごと外す。 */
    var changelogEntry: ChangelogEntry? = null

    val label: String get() = afterForm ?: beforeForm ?: ""
}

/** 単語の登録の「元に戻す」「やり直す」の履歴。メモリ上だけに持つ。 */
class EditHistory(private val limit: Int = 50) {

    private val undoSteps = ArrayDeque<EditStep>()
    private val redoSteps = ArrayDeque<EditStep>()

    val nextUndo: EditStep? get() = undoSteps.lastOrNull()
    val nextRedo: EditStep? get() = redoSteps.lastOrNull()

    fun record(step: EditStep) {
        undoSteps.addLast(step)
        if (undoSteps.size > limit) undoSteps.removeFirst()
        redoSteps.clear()
    }

    /** [applied] が false なら、もう適用できない変更なので捨てる。残すと、それより古い変更にも進めなくなる。 */
    fun finishUndo(applied: Boolean) {
        val step = undoSteps.removeLastOrNull() ?: return
        if (applied) redoSteps.addLast(step)
    }

    /** [finishUndo] のやり直し版 */
    fun finishRedo(applied: Boolean) {
        val step = redoSteps.removeLastOrNull() ?: return
        if (applied) undoSteps.addLast(step)
    }

    fun clear() {
        undoSteps.clear()
        redoSteps.clear()
    }
}
