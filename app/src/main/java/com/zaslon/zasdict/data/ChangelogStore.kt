package com.zaslon.zasdict.data

import android.content.Context
import android.net.Uri
import java.io.File
import java.security.MessageDigest
import java.time.LocalDate
import java.time.format.DateTimeFormatter

data class ChangelogEntry(
    val timestamp: String,
    val type: String,
    val form: String,
    val details: String
)

/**
 * 更新履歴（changelog）の管理。
 *
 * デスクトップ版は辞書JSONと同じ場所に <名前>_changelog.csv を保存するが、
 * Android の Storage Access Framework では隣接ファイルを自動検出・作成できない。
 * そこで本クラスは2つの保存先をサポートする:
 *
 * 1. 内部モード（既定）: アプリ内部ストレージに辞書URIごとのCSVを保持
 * 2. 外部連携モード: ユーザーが手動配置した「辞書名_changelog.csv」を
 *    一度選択して連携すると、以後そのCSVを直接読み書きする。
 *    連携時に内部履歴は外部CSVへ移行される。
 *    辞書保存（自動上書き保存を含む）のたびに flush() で追記される。
 */
class ChangelogStore(private val context: Context) {

    /** 未保存（メモリ上）のエントリ。辞書保存時にCSVへ追記される */
    val pendingEntries = mutableListOf<ChangelogEntry>()

    /** 書き出した後で「元に戻す」により取り下げたエントリ。辞書が保存されるまで CSV には残し、辞書保存時に取り除く。 */
    val pendingRemovals = mutableListOf<ChangelogEntry>()

    /** 書き出しの最中のもの。CSV に載るかどうかがまだ決まらないので、[pendingEntries] から直接は外せない。 */
    private var writingEntries: List<ChangelogEntry> = emptyList()
    private var writingRemovals: List<ChangelogEntry> = emptyList()

    // 書き出しは別スレッドで動く。連携先が遅いと長引くので、画面側が待つ stateLock は書き込み中には持たない。
    private val stateLock = Any()
    private val flushLock = Any()

    val hasPending: Boolean get() = pendingEntries.isNotEmpty() || pendingRemovals.isNotEmpty()

    private var currentKey: String? = null

    /** 辞書URIハッシュ → 連携中の外部CSV URI のマッピング */
    private val links = context.getSharedPreferences("zasdict_changelog_links", Context.MODE_PRIVATE)

    fun setDictionary(uriString: String?, clearPending: Boolean = true) {
        currentKey = uriString?.let { sha256(it) }
        if (clearPending) clearUnsaved()
    }

    private fun sha256(value: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        return digest.digest(value.toByteArray()).joinToString("") { "%02x".format(it) }
    }

    private fun internalFile(): File? {
        val key = currentKey ?: return null
        return File(context.filesDir, "changelog_$key.csv")
    }

    // ------------------------------------------------------------------
    // 外部CSV連携
    // ------------------------------------------------------------------

    fun linkedUri(): Uri? {
        val key = currentKey ?: return null
        return links.getString("uri_$key", null)?.let(Uri::parse)
    }

    fun isExternalLinked(): Boolean = linkedUri() != null

    /**
     * 手動配置されたCSVファイルを連携する。
     * 内部ストレージに既存の履歴があれば外部CSVの末尾へ移行し、内部側は削除する。
     */
    fun linkExternalCsv(uri: Uri) {
        val key = currentKey ?: throw IllegalStateException("辞書が読み込まれていません")

        // 内部履歴の移行
        val internal = internalFile()
        if (internal != null && internal.exists()) {
            val internalLines = internal.readLines()
            val dataRows = if (internalLines.size > 1) internalLines.drop(1).filter { it.isNotBlank() } else emptyList()
            if (dataRows.isNotEmpty()) {
                var text = readUriText(uri) ?: ""
                if (text.isBlank()) text = HEADER + "\n"
                if (!text.endsWith("\n")) text += "\n"
                text += dataRows.joinToString("\n") + "\n"
                writeUriText(uri, text)
            }
            internal.delete()
        } else {
            // 外部CSVが空ならヘッダだけ用意しておく
            val text = readUriText(uri)
            if (text.isNullOrBlank()) {
                writeUriText(uri, HEADER + "\n")
            }
        }

        links.edit().putString("uri_$key", uri.toString()).apply()
    }

    /** 連携を解除する（以後は内部ストレージに保存） */
    fun unlinkExternalCsv() {
        val key = currentKey ?: return
        links.edit().remove("uri_$key").apply()
    }

    private fun readUriText(uri: Uri): String? =
        context.contentResolver.openInputStream(uri)
            ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }

    private fun writeUriText(uri: Uri, text: String) {
        // クラウドプロバイダ（Box/OneDrive等）の "wt" 非対応に備えたフォールバック付き書き込み
        SafIo.writeText(context.contentResolver, uri, text)
    }

    // ------------------------------------------------------------------
    // 追記・読み出し
    // ------------------------------------------------------------------

    /** @return 記録したエントリ。記録しなかったときは null */
    fun addEntry(type: String, form: String, details: String = ""): ChangelogEntry? {
        // ADD / CHANGE の直後の CHANGE は、その語が追加・変更済みであることを繰り返すだけなので記録しない。
        // DELETE 後の CHANGE は復活を示すため残す。
        if (type == "CHANGE" && lastTypeOf(form) in setOf("ADD", "CHANGE")) return null
        val timestamp = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
        val entry = ChangelogEntry(timestamp, type, form, details)
        synchronized(stateLock) { pendingEntries.add(entry) }
        return entry
    }

    /** 変更を元に戻したときに、その記録を取り下げる。書き出し済みなら、次の辞書保存で CSV から取り除く。 */
    fun withdraw(entry: ChangelogEntry) = synchronized(stateLock) {
        val writing = writingEntries.any { it === entry }
        if (writing || !pendingEntries.removeSame(entry)) pendingRemovals.add(entry)
    }

    /**
     * [withdraw] した記録を戻す。
     * @return 次に [withdraw] へ渡すエントリ
     */
    fun restore(entry: ChangelogEntry): ChangelogEntry = synchronized(stateLock) {
        val writing = writingRemovals.any { it === entry }
        if (!writing && pendingRemovals.removeSame(entry)) return entry
        // 書き出しが終わると、書き出したエントリを参照で探して保留から外す。巻き込まれないよう別のものにする。
        entry.copy().also { pendingEntries.add(it) }
    }

    /** 同じ内容の記録が複数あり得るので、値ではなく参照で探す */
    private fun MutableList<ChangelogEntry>.removeSame(entry: ChangelogEntry): Boolean {
        val index = indexOfLast { it === entry }
        if (index >= 0) removeAt(index)
        return index >= 0
    }

    /**
     * 同一見出し語について最後に記録された種別。未記録なら null。
     * 日付での区切りは設けず、CSV全履歴を通した最後の行で判定する。
     * 見出し語のリネーム後は新しい見出し語に履歴がないため null になる。
     */
    private fun lastTypeOf(form: String): String? {
        pendingEntries.lastOrNull { it.form == form }?.let { return it.type }
        return try {
            readAll().lastOrNull { it.form == form }?.type
        } catch (e: Exception) {
            null
        }
    }

    /**
     * 辞書保存時に呼び出し、保留中エントリをCSVへ追記し、取り下げたエントリをCSVから取り除く。
     * 外部CSV連携中は外部ファイルへ、未連携なら内部ストレージへ書き込む。
     * @return 書き込みに成功したか（失敗時は保留エントリを保持したまま false）
     */
    fun flush(): Boolean = synchronized(flushLock) {
        val (entries, removals) = synchronized(stateLock) {
            writingEntries = pendingEntries.toList()
            writingRemovals = pendingRemovals.toList()
            writingEntries to writingRemovals
        }
        val written = try {
            (entries.isEmpty() && removals.isEmpty()) || writeChanges(entries, removals)
        } catch (e: Exception) {
            false
        }
        synchronized(stateLock) {
            if (written) {
                entries.forEach { pendingEntries.removeSame(it) }
                removals.forEach { pendingRemovals.removeSame(it) }
            }
            writingEntries = emptyList()
            writingRemovals = emptyList()
        }
        written
    }

    private fun writeChanges(entries: List<ChangelogEntry>, removals: List<ChangelogEntry>): Boolean {
        val uri = linkedUri()
        if (uri != null) {
            // SAFプロバイダの append 非対応に備え、全文を書き直す
            writeUriText(uri, applyChanges(readUriText(uri) ?: "", entries, removals))
            return true
        }
        val f = internalFile() ?: return false
        val text = applyChanges(if (f.exists()) f.readText() else "", entries, removals)
        // 書いている最中に終了されても、それまでの履歴が壊れずに残るようにする
        val tmp = File(f.path + ".tmp")
        tmp.writeText(text)
        return tmp.renameTo(f)
    }

    /** Dropboxからダウンロードしたテキストを内部ファイルに書き込む（pendingEntriesは保持） */
    fun loadFromText(csvText: String) {
        val f = internalFile() ?: return
        if (csvText.isNotBlank()) f.writeText(csvText)
    }

    fun exists(): Boolean {
        if (isExternalLinked()) return true
        return internalFile()?.exists() == true
    }

    /** アプリ内部の履歴ファイルと未保存エントリをすべて削除する */
    fun clearInternal() {
        clearUnsaved()
        internalFile()?.delete()
    }

    /**
     * 未保存（メモリ上）のエントリだけを破棄する。保存済みのCSVには触れない。
     * 取り下げは、元に戻した後の辞書に履歴を合わせるためのものなので残す。
     * 外部CSV連携中・クラウド連携中は保存済み履歴の実体がアプリ外にあるため、こちらを使う。
     */
    fun clearPending() = synchronized(stateLock) { pendingEntries.clear() }

    private fun clearUnsaved() = synchronized(stateLock) {
        pendingEntries.clear()
        pendingRemovals.clear()
    }

    /** 書き出し済みの記録。取り下げたものは、CSV にまだ残っていても含めない。 */
    fun readAll(): List<ChangelogEntry> {
        val text = currentCsvText() ?: return emptyList()
        val removals = synchronized(stateLock) { pendingRemovals.toList() }
        return applyChanges(text, emptyList(), removals).split("\n").drop(1).mapNotNull(::parseEntry)
    }

    /** 現在の保存先（外部優先）のCSV全文。読めない場合は内部へフォールバック */
    private fun currentCsvText(): String? {
        linkedUri()?.let { uri ->
            try {
                return readUriText(uri)
            } catch (e: Exception) {
                // 外部CSVが移動・削除された場合は内部へフォールバック
            }
        }
        val f = internalFile() ?: return null
        return if (f.exists()) f.readText() else null
    }

    fun exportCsvText(): String = currentCsvText() ?: ""

    companion object {
        const val HEADER = "timestamp,type,form,details"

        /**
         * CSV 全文に [entries] を追記し、[removals] を取り除いた全文を返す。
         * 追記を先にするのは、追記と取り下げの両方が溜まっているエントリがあり得るため。
         * 他の行は、アプリの外で書かれたものも含めて元の文字列のまま残す。
         */
        internal fun applyChanges(
            text: String,
            entries: List<ChangelogEntry>,
            removals: List<ChangelogEntry>
        ): String {
            var body = text.ifBlank { HEADER + "\n" }
            if (!body.endsWith("\n")) body += "\n"
            val lines = body.removeSuffix("\n").split("\n").toMutableList()
            entries.forEach { lines.add(csvRow(listOf(it.timestamp, it.type, it.form, it.details))) }
            for (removal in removals) {
                val index = lines.indexOfLast { parseEntry(it) == removal }
                // 0 行目は見出し
                if (index > 0) lines.removeAt(index)
            }
            return lines.joinToString("\n", postfix = "\n")
        }

        private fun parseEntry(line: String): ChangelogEntry? {
            if (line.isBlank()) return null
            val cols = parseCsvLine(line.removeSuffix("\r"))
            if (cols.size < 3) return null
            return ChangelogEntry(cols[0], cols[1], cols[2], cols.getOrElse(3) { "" })
        }

        // ------------------------------------------------------------------
        // CSVユーティリティ
        // ------------------------------------------------------------------

        private fun csvRow(cols: List<String>): String =
            cols.joinToString(",") { col ->
                if (col.contains(',') || col.contains('"') || col.contains('\n')) {
                    "\"" + col.replace("\"", "\"\"") + "\""
                } else col
            }

        private fun parseCsvLine(line: String): List<String> {
            val result = mutableListOf<String>()
            val sb = StringBuilder()
            var inQuotes = false
            var i = 0
            while (i < line.length) {
                val c = line[i]
                when {
                    inQuotes && c == '"' && i + 1 < line.length && line[i + 1] == '"' -> {
                        sb.append('"'); i++
                    }
                    c == '"' -> inQuotes = !inQuotes
                    c == ',' && !inQuotes -> {
                        result.add(sb.toString()); sb.clear()
                    }
                    else -> sb.append(c)
                }
                i++
            }
            result.add(sb.toString())
            return result
        }
    }
}
