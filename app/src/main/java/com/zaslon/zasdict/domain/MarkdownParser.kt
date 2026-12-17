package com.zaslon.zasdict.domain

// ============================================================================
// Markdown AST。MarkdownView がこれだけを見て描画する。
// ============================================================================
sealed class MdNode
class MdParagraph(val inlines: List<MdInline>) : MdNode()
class MdHeading(val level: Int, val inlines: List<MdInline>) : MdNode()
class MdCodeBlock(val text: String) : MdNode()
class MdQuote(val blocks: List<MdNode>) : MdNode()
class MdList(val ordered: Boolean, val start: Int, val items: List<List<MdNode>>) : MdNode()
object MdThematicBreak : MdNode()

enum class MdAlign { NONE, LEFT, CENTER, RIGHT }

/** GFM パイプ表。head は常に 1 行、body は 0 行以上。各行のセル数と aligns の長さは列数に揃っている。 */
class MdTable(val aligns: List<MdAlign>, val head: List<List<MdInline>>, val body: List<List<List<MdInline>>>) : MdNode()

sealed class MdInline
class MdText(var value: String) : MdInline()
object MdSoftBreak : MdInline()
object MdHardBreak : MdInline()
class MdCodeSpan(val value: String) : MdInline()
class MdLink(val url: String, val title: String?, val children: MutableList<MdInline> = mutableListOf()) : MdInline()
class MdEm(val children: MutableList<MdInline> = mutableListOf()) : MdInline()
class MdStrong(val children: MutableList<MdInline> = mutableListOf()) : MdInline()
class MdStrike(val children: MutableList<MdInline> = mutableListOf()) : MdInline()

/**
 * 実用的な CommonMark サブセット＋GFM 表・取り消し線のパーサー。ZasDictWin の MarkdownParser.cs と同じ結果になるよう移植している。
 * インライン（強調・コード・リンク等）は markdown-it と同一アルゴリズム（delimiter stack / processDelimiters）に、
 * markdown-it-cjk-friendly の scanDelims 上書きを組み込んだもので、CJK 文字の隣でも `*` による強調が効く。
 * HTML ブロック・参照リンク・画像には対応しない（文字として残る）。
 */
object MarkdownParser {
    fun parse(text: String?): List<MdNode> = MdBlocks.parse(text ?: "")
}

// ============================================================================
// ブロックレベルパーサー
// ============================================================================
private object MdBlocks {
    private val setextRe = Regex("^ {0,3}(=+|-+) *$")
    private val delimCellRe = Regex("^:?-+:?$")

    private class ListMarker(val indent: Int, val ordered: Boolean, val number: Int, val contentCol: Int)
    private class Fence(val ch: Char, val len: Int)

    fun parse(text: String): List<MdNode> {
        val lines = text.replace("\r\n", "\n").replace('\r', '\n').split('\n')
        val blocks = ArrayList<MdNode>()
        var i = 0
        while (i < lines.size) {
            val line = lines[i]
            if (isBlank(line)) { i++; continue }

            // GFM 表（markdown-it v14 ではブロックルールの中で最初に試される。段落を中断できる）。
            val table = tryTable(lines, i)
            if (table != null) {
                blocks.add(table.first)
                i = table.second
                continue
            }

            // 囲みコードブロック（``` / ~~~）。閉じフェンスが無い場合は末尾まで。
            val fence = tryFenceOpen(line)
            if (fence != null) {
                var j = i + 1
                while (j < lines.size && !isFenceClose(lines[j], fence)) j++
                val content = StringBuilder()
                for (k in i + 1 until j) content.append(lines[k]).append('\n')
                blocks.add(MdCodeBlock(content.toString()))
                i = if (j < lines.size) j + 1 else lines.size
                continue
            }

            val atx = tryAtx(line)
            if (atx > 0) {
                blocks.add(MdHeading(atx, MdInlines.parse(atxContent(line))))
                i++
                continue
            }

            // 水平線（リストより先に判定する：*** は HR）
            if (isThematicBreak(line)) {
                blocks.add(MdThematicBreak)
                i++
                continue
            }

            val qInd = indentOf(line)
            if (qInd <= 3 && qInd < line.length && line[qInd] == '>') {
                val quote = ArrayList<String>()
                while (i < lines.size) {
                    val l = lines[i]
                    if (isBlank(l)) break
                    val ind = indentOf(l)
                    if (ind > 3 || l[ind] != '>') break
                    var rest = l.substring(ind + 1)
                    if (rest.startsWith(" ")) rest = rest.substring(1)
                    quote.add(rest)
                    i++
                }
                blocks.add(MdQuote(parse(quote.joinToString("\n"))))
                continue
            }

            val first = tryListItem(line)
            if (first != null) {
                val items = ArrayList<List<MdNode>>()
                while (i < lines.size && !isBlank(lines[i])) {
                    val m = tryListItem(lines[i]) ?: break
                    if (m.ordered != first.ordered || m.indent != first.indent) break
                    i++
                    // 遅延継続行はブロックのインデントを持たないため、デデントしてはいけない（markdown-it 準拠）。
                    val itemLines = arrayListOf(lines[i - 1] to false)
                    while (i < lines.size) {
                        val l = lines[i]
                        if (isBlank(l)) {
                            // 空行の次が本文列に達していればこの項目の続き（緩いリスト）として吸収。
                            var k = i
                            while (k < lines.size && isBlank(lines[k])) k++
                            if (k < lines.size && indentOf(lines[k]) >= m.contentCol) {
                                while (i < k) { itemLines.add("" to false); i++ }
                                continue
                            }
                            break
                        }
                        if (indentOf(l) >= m.contentCol) { itemLines.add(l to false); i++; continue }
                        // 遅延段落継続：マーカーやブロック開始でない素のテキスト行のみ吸収。
                        val blocked = tryListItem(l) != null || tryFenceOpen(l) != null || tryAtx(l) > 0 || isThematicBreak(l)
                        if (!blocked && l[indentOf(l)] != '>' && !isBlank(itemLines.last().first)) {
                            itemLines.add(l to true); i++; continue
                        }
                        break
                    }
                    val dedented = itemLines.map { (l, lazy) ->
                        if (lazy) l else if (l.length > m.contentCol) l.substring(m.contentCol) else ""
                    }
                    items.add(parse(dedented.joinToString("\n")))
                    // 兄弟項目の間の空行を飛ばす（緩いリストでも項目を続けられるようにする）。
                    var m3 = i
                    while (m3 < lines.size && isBlank(lines[m3])) m3++
                    if (m3 < lines.size && indentOf(lines[m3]) == first.indent &&
                        tryListItem(lines[m3])?.ordered == first.ordered
                    ) i = m3
                }
                blocks.add(MdList(first.ordered, first.number, items))
                continue
            }

            // 字下げコードブロック（4 スペース以上）
            if (indentOf(line) >= 4) {
                val codeLines = ArrayList<String>()
                while (i < lines.size) {
                    val l = lines[i]
                    if (isBlank(l)) { codeLines.add(""); i++; continue }
                    if (indentOf(l) < 4) break
                    codeLines.add(l.substring(4))
                    i++
                }
                while (codeLines.isNotEmpty() && codeLines.last().isEmpty()) codeLines.removeAt(codeLines.size - 1)
                blocks.add(MdCodeBlock(codeLines.joinToString("\n") + "\n"))
                continue
            }

            // 段落（直後に setext アンダースコアが続けば見出しになる）
            val para = arrayListOf(line)
            i++
            var setextDone = false
            while (i < lines.size) {
                val l = lines[i]
                if (isBlank(l)) break
                if (setextRe.matches(l)) {
                    val level = if (l.trimStart()[0] == '=') 1 else 2
                    blocks.add(MdHeading(level, MdInlines.parse(para.joinToString("\n"))))
                    i++
                    setextDone = true
                    break
                }
                val ind = indentOf(l)
                if (ind <= 3 && l[ind] == '>') break
                if (tryFenceOpen(l) != null) break
                if (tryAtx(l) > 0) break
                if (isThematicBreak(l)) break
                if (tryListItem(l) != null) break
                // GFM 表は段落を中断する（markdown-it の paragraph terminator rules と同じ）。
                if (tryTable(lines, i) != null) break
                para.add(l)
                i++
            }
            if (!setextDone) blocks.add(MdParagraph(MdInlines.parse(para.joinToString("\n"))))
        }
        return blocks
    }

    // C# の string.Trim と同じく Unicode 空白で判定する（Kotlin の isBlank も同様）。
    private fun isBlank(s: String) = s.isBlank()

    private fun indentOf(s: String): Int {
        var n = 0
        while (n < s.length && s[n] == ' ') n++
        return n
    }

    private fun tryFenceOpen(line: String): Fence? {
        val ind = indentOf(line)
        if (ind > 3 || ind >= line.length) return null
        val ch = line[ind]
        if (ch != '`' && ch != '~') return null
        var len = 0
        while (ind + len < line.length && line[ind + len] == ch) len++
        if (len < 3) return null
        if (ch == '`' && line.substring(ind + len).contains('`')) return null // 情報文字列に ` が含まれる囲みは不可
        return Fence(ch, len)
    }

    private fun isFenceClose(line: String, fence: Fence): Boolean {
        val ind = indentOf(line)
        if (ind > 3 || ind >= line.length) return false
        if (line[ind] != fence.ch) return false
        var len = 0
        while (ind + len < line.length && line[ind + len] == fence.ch) len++
        return len >= fence.len && line.substring(ind + len).isBlank()
    }

    /** ATX 見出しのレベル。見出しでなければ 0。 */
    private fun tryAtx(line: String): Int {
        var level = 0
        val ind = indentOf(line)
        if (ind > 3 || ind >= line.length) return 0
        while (ind + level < line.length && line[ind + level] == '#' && level < 6) level++
        if (level == 0) return 0
        if (ind + level < line.length && line[ind + level] != ' ') return 0 // # の後は空白か行末
        return level
    }

    private fun atxContent(line: String): String {
        var pos = indentOf(line)
        while (pos < line.length && line[pos] == '#') pos++
        var max = line.length
        while (max > pos && (line[max - 1] == ' ' || line[max - 1] == '\t')) max--
        var closing = max
        while (closing > pos && line[closing - 1] == '#') closing--
        // 行末の # の連なりが閉じになるのは、直前が空白のときだけ（「C#」の # は見出しの中身）。markdown-it と同じ。
        if (closing > pos && (line[closing - 1] == ' ' || line[closing - 1] == '\t')) max = closing
        return line.substring(pos, max).trim()
    }

    private fun isThematicBreak(line: String): Boolean {
        if (indentOf(line) > 3) return false
        var ch = '\u0000'
        var count = 0
        for (c in line.trimEnd()) {
            if (c == ' ') continue
            if (ch == '\u0000') ch = c
            else if (c != ch) return false
            count++
        }
        return (ch == '-' || ch == '*' || ch == '_') && count >= 3
    }

    private fun isDelimChar(c: Char) = c == '|' || c == '-' || c == ':' || c == ' ' || c == '\t'

    /** markdown-it の escapedSplit：バックスラッシュでエスケープされたパイプを区切りとして扱わず、
     *  エスケープ記号自身を除いてセルへ復元する。 */
    private fun escapedSplit(str: String): MutableList<String> {
        val result = ArrayList<String>()
        val max = str.length
        var pos = 0
        var lastPos = 0
        var current = ""
        var isEscaped = false
        var ch = if (max > 0) str[0] else '\u0000'
        while (pos < max) {
            if (ch == '|') {
                if (!isEscaped) {
                    result.add(current + str.substring(lastPos, pos))
                    current = ""
                    lastPos = pos + 1
                } else {
                    val len = maxOf(0, pos - 1 - lastPos)
                    current += str.substring(lastPos, lastPos + len)
                    lastPos = pos
                }
            }
            isEscaped = ch == '\\'
            pos++
            ch = if (pos < max) str[pos] else '\u0000'
        }
        result.add(current + str.substring(lastPos))
        return result
    }

    private fun trimBoundaryCells(cols: MutableList<String>) {
        if (cols.isNotEmpty() && cols[0].isEmpty()) cols.removeAt(0)
        if (cols.isNotEmpty() && cols.last().isEmpty()) cols.removeAt(cols.size - 1)
    }

    /** GFM 表の判定と構築（markdown-it v14 の table ルールに準拠、blkIndent=0 前提。
     *  引用やリストの内側は再帰 parse 経由で到達するため、それで同じ結果になる）。戻り値は表と次の行番号。 */
    private fun tryTable(lines: List<String>, start: Int): Pair<MdTable, Int>? {
        // ヘッダー行 + 区切り行が存在すること。
        if (start + 2 > lines.size) return null

        val dline = lines[start + 1]
        if (isBlank(dline)) return null
        if (indentOf(dline) >= 4) return null
        val dt = dline.trim()
        // 先頭 2 文字は | - : のいずれか（2 文字目は空白可）。1 文字目 '-' + 空白 は区切りにならない。
        if (dt.length < 2) return null
        val first = dt[0]
        val second = dt[1]
        if (first != '|' && first != '-' && first != ':') return null
        if (second != '|' && second != '-' && second != ':' && second != ' ' && second != '\t') return null
        if (first == '-' && (second == ' ' || second == '\t')) return null
        for (p in 2 until dt.length) if (!isDelimChar(dt[p])) return null

        // 区切り行から列数と整列を作る。先頭 / 末尾の空セル（境界パイプ）は列に数えない。
        val aligns = ArrayList<MdAlign>()
        val dcols = dt.split('|')
        for ((c, raw) in dcols.withIndex()) {
            val t = raw.trim()
            if (t.isEmpty()) {
                if (c == 0 || c == dcols.size - 1) continue
                return null
            }
            if (!delimCellRe.matches(t)) return null
            val left = t[0] == ':'
            val right = t.last() == ':'
            aligns.add(
                if (right) (if (left) MdAlign.CENTER else MdAlign.RIGHT)
                else (if (left) MdAlign.LEFT else MdAlign.NONE)
            )
        }

        val hraw = lines[start]
        if (indentOf(hraw) >= 4) return null
        val htext = hraw.trim()
        if (htext.indexOf('|') < 0) return null
        val hcols = escapedSplit(htext)
        trimBoundaryCells(hcols)
        val columnCount = hcols.size
        if (columnCount == 0 || columnCount != aligns.size) return null

        val head = hcols.map { MdInlines.parse(it.trim()) }

        // 本文行。空行 / インデント 4 以上 / 引用系ターミネーター（hr・fence・引用・リスト・見出し）で終了。
        val body = ArrayList<List<List<MdInline>>>()
        var autocompleted = 0
        var nl = start + 2
        while (nl < lines.size) {
            val l = lines[nl]
            if (isBlank(l)) break
            val ind = indentOf(l)
            val blocked = tryListItem(l) != null || tryFenceOpen(l) != null || tryAtx(l) > 0 ||
                isThematicBreak(l) || (ind <= 3 && l[ind] == '>')
            if (blocked) break
            val lt = l.trim()
            if (lt.isEmpty()) break
            if (ind >= 4) break
            val bcols = escapedSplit(lt)
            trimBoundaryCells(bcols)
            autocompleted += columnCount - bcols.size
            if (autocompleted > 65536) break
            body.add(List(columnCount) { c -> MdInlines.parse(if (c < bcols.size) bcols[c].trim() else "") })
            nl++
        }
        return MdTable(aligns, head, body) to nl
    }

    private fun tryListItem(line: String): ListMarker? {
        var indent = 0
        while (indent < line.length && line[indent] == ' ') indent++
        if (indent > 3 || indent >= line.length) return null
        val c = line[indent]
        var ordered = false
        var number = 1
        val markerEnd: Int
        if (c == '-' || c == '+' || c == '*') {
            markerEnd = indent + 1
        } else if (c in '0'..'9') {
            var j = indent
            while (j < line.length && line[j] in '0'..'9') j++
            if (j - indent > 9) return null
            if (j >= line.length || (line[j] != '.' && line[j] != ')')) return null
            ordered = true
            number = line.substring(indent, j).toInt()
            markerEnd = j + 1
        } else return null
        if (markerEnd < line.length && line[markerEnd] != ' ') return null // マーカー後は空白必須（*字 は項目でない）
        return ListMarker(indent, ordered, number, markerEnd + 1)
    }
}

// ============================================================================
// インラインパーサー（markdown-it の rules_inline を移植、scanDelims は CJK 対応版）
// ============================================================================
private object MdInlines {
    private class State(val src: String) {
        var pos = 0
        var posMax = src.length
        val tokens = ArrayList<Tok>()
        var delims = ArrayList<Delim>()
        val pending = StringBuilder()
        var backticks: Map<Int, Int>? = null
        var linkLevel = 0
    }

    private class Tok(var type: String = "text", var content: String = "") {
        var url: String? = null
        var title: String? = null
    }

    private class Delim(
        val marker: Char,
        val length: Int,     // 連続マーカー数（~~ は 0）
        val token: Int,      // tokens 内のインデックス
        var open: Boolean,
        var close: Boolean,
    ) {
        var end = -1         // 対応する closer の delims インデックス
    }

    private class Scanned(val canOpen: Boolean, val canClose: Boolean, val length: Int)

    private val textTerminators = setOf(
        '\n', '!', '#', '$', '%', '&', '*', '+', '-', ':', '<', '=', '>', '@', '[', '\\',
        ']', '^', '_', '`', '{', '}', '~'
    )

    private val digitalEntityRe = java.util.regex.Pattern.compile("&#((?:x[0-9a-fA-F]{1,6}|[0-9]{1,7}));")
    private val autolinkUrlRe = Regex("^[a-zA-Z][a-zA-Z0-9+.-]{1,31}:[^<>\\x00-\\x20]*$")
    private val autolinkEmailRe = Regex(
        "^[a-zA-Z0-9.!#$%&'*+/=?^_`{|}~-]+@[a-zA-Z0-9](?:[a-zA-Z0-9-]{0,61}[a-zA-Z0-9])?(?:\\.[a-zA-Z0-9](?:[a-zA-Z0-9-]{0,61}[a-zA-Z0-9])?)*$"
    )
    private val dangerousProtocolRe = Regex("^(javascript|vbscript|file)\\b", RegexOption.IGNORE_CASE)

    private val namedEntities = mapOf(
        "amp" to "&", "lt" to "<", "gt" to ">", "quot" to "\"", "apos" to "'",
        "nbsp" to "\u00A0", "copy" to "\u00A9", "reg" to "\u00AE", "trade" to "\u2122",
        "hellip" to "\u2026", "mdash" to "\u2014", "ndash" to "\u2013",
        "lsquo" to "\u2018", "rsquo" to "\u2019", "ldquo" to "\u201C", "rdquo" to "\u201D",
        "dagger" to "\u2020", "Dagger" to "\u2021", "bull" to "\u2022",
        "permil" to "\u2030", "laquo" to "\u00AB", "raquo" to "\u00BB",
        "middot" to "\u00B7", "deg" to "\u00B0", "plusmn" to "\u00B1",
        "times" to "\u00D7", "divide" to "\u00F7",
        "larr" to "\u2190", "uarr" to "\u2191", "rarr" to "\u2192", "darr" to "\u2193",
        "harr" to "\u2194", "crarr" to "\u21B5",
        "spades" to "\u2660", "clubs" to "\u2663", "hearts" to "\u2665", "diams" to "\u2666",
    )

    fun parse(text: String): List<MdInline> {
        val st = State(text)
        tokenize(st)
        processDelimiters(st.delims)
        emphasisPostProcess(st)
        strikePostProcess(st)
        return buildTree(st.tokens)
    }

    private fun flush(st: State) {
        if (st.pending.isNotEmpty()) {
            st.tokens.add(Tok("text", st.pending.toString()))
            st.pending.setLength(0)
        }
    }

    private fun push(st: State, type: String): Tok {
        flush(st)
        val tok = Tok(type)
        st.tokens.add(tok)
        return tok
    }

    private fun tokenize(st: State) {
        while (st.pos < st.posMax) {
            val oldPos = st.pos
            if (ruleText(st) || ruleNewline(st) || ruleEscape(st) || ruleBacktick(st) ||
                ruleStrike(st) || ruleEmphasis(st) || ruleLink(st) || ruleAutolink(st) || ruleEntity(st)
            ) continue
            st.pending.append(st.src[st.pos])
            st.pos = oldPos + 1
        }
        flush(st)
    }

    private fun ruleText(st: State): Boolean {
        var pos = st.pos
        while (pos < st.posMax && st.src[pos] !in textTerminators) pos++
        if (pos == st.pos) return false
        st.pending.append(st.src, st.pos, pos)
        st.pos = pos
        return true
    }

    private fun ruleNewline(st: State): Boolean {
        if (st.src[st.pos] != '\n') return false
        val pmax = st.pending.length - 1
        if (pmax >= 1 && st.pending[pmax] == ' ' && st.pending[pmax - 1] == ' ') {
            var ws = pmax - 1
            while (ws >= 1 && st.pending[ws - 1] == ' ') ws--
            st.pending.setLength(ws)
            push(st, "hardbreak")
        } else {
            push(st, "softbreak")
        }
        st.pos++
        while (st.pos < st.posMax && isMdWhiteSpace(cpAt(st.src, st.pos))) st.pos++
        return true
    }

    private fun ruleEscape(st: State): Boolean {
        if (st.src[st.pos] != '\\') return false
        var pos = st.pos + 1
        if (pos >= st.posMax) return false
        val ch = st.src[pos]
        if (ch == '\n') {
            push(st, "hardbreak")
            pos++
            while (pos < st.posMax && isMdWhiteSpace(cpAt(st.src, pos))) pos++
            st.pos = pos
            return true
        }
        if (ch == ' ') {
            push(st, "text").content = "\\"
            st.pos = pos
            return true
        }
        if (isMdAsciiPunct(ch.code)) {
            push(st, "text").content = ch.toString()
            st.pos = pos + 1
            return true
        }
        return false
    }

    private fun ruleBacktick(st: State): Boolean {
        val start = st.pos
        if (st.src[start] != '`') return false
        var pos = start + 1
        while (pos < st.posMax && st.src[pos] == '`') pos++
        val openLen = pos - start

        val runs = st.backticks ?: buildBacktickRuns(st.src).also { st.backticks = it }
        val lastRun = runs[openLen]
        if (lastRun != null && lastRun >= pos) {
            var matchEnd = pos
            while (true) {
                val matchStart = st.src.indexOf('`', matchEnd)
                if (matchStart < 0 || matchStart >= st.posMax) break
                matchEnd = matchStart + 1
                while (matchEnd < st.posMax && st.src[matchEnd] == '`') matchEnd++
                if (matchEnd > st.posMax) break
                if (matchEnd - matchStart == openLen) {
                    var content = st.src.substring(pos, matchStart).replace("\n", " ")
                    if (content.length >= 2 && content.startsWith(" ") && content.endsWith(" ") && content.trim(' ').isNotEmpty())
                        content = content.substring(1, content.length - 1)
                    push(st, "code").content = content
                    st.pos = matchEnd
                    return true
                }
            }
        }
        // 閉じが見つからない：開始シーケンスをリテラルとして扱う（markdown-it と同じ）
        st.pending.append(st.src, start, start + openLen)
        st.pos = pos
        return true
    }

    private fun ruleStrike(st: State): Boolean {
        val start = st.pos
        if (st.src[start] != '~') return false
        val scanned = scanDelims(st, start, canSplitWord = true)
        var len = scanned.length
        if (len < 2) return false
        if (len % 2 == 1) {
            push(st, "text").content = "~"
            len--
        }
        var i = 0
        while (i < len) {
            push(st, "text").content = "~~"
            st.delims.add(Delim('~', 0, st.tokens.size - 1, scanned.canOpen, scanned.canClose))
            i += 2
        }
        st.pos += scanned.length
        return true
    }

    private fun ruleEmphasis(st: State): Boolean {
        val marker = st.src[st.pos]
        if (marker != '*' && marker != '_') return false
        val scanned = scanDelims(st, st.pos, canSplitWord = marker == '*')
        repeat(scanned.length) {
            push(st, "text").content = marker.toString()
            st.delims.add(Delim(marker, scanned.length, st.tokens.size - 1, scanned.canOpen, scanned.canClose))
        }
        st.pos += scanned.length
        return true
    }

    private fun ruleLink(st: State): Boolean {
        if (st.src[st.pos] != '[' || st.linkLevel > 0) return false
        val start = st.pos
        val labelEnd = parseLinkLabel(st.src, st.pos + 1)
        if (labelEnd < 0) return false
        var pos = labelEnd + 1
        if (pos >= st.posMax || st.src[pos] != '(') return false
        pos++
        while (pos < st.posMax && isMdWhiteSpace(cpAt(st.src, pos))) pos++

        val dest = parseLinkDestination(st.src, pos) ?: return false
        pos = dest.second
        if (!isValidLink(dest.first)) return false
        val href = normalizeLink(dest.first)
        while (pos < st.posMax && isMdWhiteSpace(cpAt(st.src, pos))) pos++

        var title: String? = null
        val t = parseLinkTitle(st.src, pos)
        if (t != null) {
            title = t.first
            pos = t.second
            while (pos < st.posMax && isMdWhiteSpace(cpAt(st.src, pos))) pos++
        }
        if (pos >= st.posMax || st.src[pos] != ')') return false
        pos++

        val openTok = push(st, "link_open")
        openTok.url = href
        openTok.title = title

        // ラベル内部をインラインとして再帰解析（ネストした強調等はここで処理）
        val savedMax = st.posMax
        val savedLinkLevel = st.linkLevel
        val savedDelims = st.delims
        st.pos = start + 1
        st.posMax = labelEnd
        st.linkLevel++
        st.delims = ArrayList()
        tokenize(st)
        processDelimiters(st.delims)
        emphasisPostProcess(st)
        strikePostProcess(st)
        st.delims = savedDelims
        st.pos = pos
        st.posMax = savedMax
        st.linkLevel = savedLinkLevel

        push(st, "link_close")
        return true
    }

    private fun ruleAutolink(st: State): Boolean {
        if (st.src[st.pos] != '<') return false
        var pos = st.pos + 1
        while (pos < st.posMax && st.src[pos] != '>' && st.src[pos] != '<' && st.src[pos] != '\n') pos++
        if (pos >= st.posMax || st.src[pos] != '>') return false
        val url = st.src.substring(st.pos + 1, pos)
        val href = when {
            autolinkUrlRe.matches(url) -> {
                if (!isValidLink(url)) return false
                url
            }
            autolinkEmailRe.matches(url) -> "mailto:$url"
            else -> return false
        }
        push(st, "link_open").url = href
        push(st, "text").content = url
        push(st, "link_close")
        st.pos = pos + 1
        return true
    }

    private fun ruleEntity(st: State): Boolean {
        if (st.src[st.pos] != '&') return false
        val pos = st.pos
        val max = st.posMax
        if (pos + 1 >= max) return false
        if (st.src[pos + 1] == '#') {
            val m = digitalEntityRe.matcher(st.src).region(pos, st.src.length)
            if (!m.lookingAt()) return false
            val body = m.group(1)!!
            val code = (if (body[0] == 'x' || body[0] == 'X') body.substring(1).toIntOrNull(16) else body.toIntOrNull())
                ?: return false
            if (code < 1 || code > 0x10FFFF || code in 0xD800..0xDFFF) return false
            push(st, "text").content = String(Character.toChars(code))
            st.pos = m.end()
            return true
        }
        var j = pos + 1
        while (j < max && st.src[j].isLetter()) j++
        if (j >= max || st.src[j] != ';') return false
        val value = namedEntities[st.src.substring(pos + 1, j)] ?: return false
        push(st, "text").content = value
        st.pos = j + 1
        return true
    }

    // ---- リンク解析ヘルパー（markdown-it の rules_inline/helpers を移植）----

    private fun parseLinkLabel(src: String, start: Int): Int {
        val max = src.length
        var pos = start
        var level = 0
        while (true) {
            if (pos >= max) return -1
            val ch = src[pos]
            if (ch == '\\') { pos += 2; continue }
            if (ch == ']') {
                if (level == 0) return pos
                level--
            } else if (ch == '[') level++
            pos++
        }
    }

    /** 戻り値は（宛先, 読み終えた位置）。宛先として読めなければ null。 */
    private fun parseLinkDestination(src: String, startPos: Int): Pair<String, Int>? {
        val max = src.length
        var pos = startPos
        while (pos < max && isMdWhiteSpace(cpAt(src, pos))) pos++
        if (pos >= max) return null
        if (src[pos] == '<') {
            pos++
            val sb = StringBuilder()
            while (true) {
                if (pos >= max) return null
                val ch = src[pos]
                if (ch == '>') return sb.toString() to pos + 1
                // <> 内は空白を許容（改行のみ不可）。markdown-it と同じ。
                if (ch == '\n') return null
                if (ch == '\\' && pos + 1 < max && isMdAsciiPunct(src[pos + 1].code)) {
                    sb.append(src[pos + 1]); pos += 2; continue
                }
                sb.append(ch)
                pos++
            }
        }
        var level = 0
        val sb = StringBuilder()
        while (true) {
            if (pos >= max) return null
            val code = cpAt(src, pos)
            if (code == 0x20 || isMdWhiteSpace(code)) break
            val ch = src[pos]
            if (code == '('.code) level++
            else if (code == ')'.code) {
                if (level == 0) break
                level--
            } else if (code == '\\'.code) {
                if (pos + 1 < max && isMdAsciiPunct(src[pos + 1].code)) {
                    sb.append(src[pos + 1]); pos += 2; continue
                }
            }
            sb.append(ch)
            pos++
        }
        if (sb.isEmpty()) return null
        return sb.toString() to pos
    }

    /** 戻り値は（タイトル, 読み終えた位置）。タイトルが無ければ null。 */
    private fun parseLinkTitle(src: String, startPos: Int): Pair<String, Int>? {
        val max = src.length
        var pos = startPos
        while (pos < max && isMdWhiteSpace(cpAt(src, pos))) pos++
        if (pos >= max) return null
        val quote = src[pos]
        if (quote != '\'' && quote != '(' && quote != '"') return null
        pos++
        val start = pos
        while (true) {
            if (pos >= max) return null
            val ch = src[pos]
            if (ch == '\\') {
                if (pos + 1 < max && isMdAsciiPunct(src[pos + 1].code)) pos++
            } else if (ch == quote) {
                return src.substring(start, pos) to pos + 1
            }
            pos++
        }
    }

    private fun isValidLink(link: String): Boolean {
        if (link.isEmpty()) return false
        val colon = link.indexOf(':')
        if (colon > 0 && dangerousProtocolRe.containsMatchIn(link.substring(0, colon))) return false
        return true
    }

    // mdurl.encode の既定文字集合（この他は英数字と既存の %XX エスケープを保持）。
    private const val LINK_ENCODE_SAFE = ";/?:@&=+$,-_.!~*'()#"

    private fun isHex(c: Char) = c in '0'..'9' || c in 'a'..'f' || c in 'A'..'F'

    // markdown-it の normalizeLink（mdurl.encode, keepEscaped=true）相当。
    private fun normalizeLink(url: String): String {
        val sb = StringBuilder(url.length)
        var i = 0
        while (i < url.length) {
            val c = url[i]
            if (c == '%' && i + 2 < url.length && isHex(url[i + 1]) && isHex(url[i + 2])) {
                sb.append(url, i, i + 3); i += 3; continue
            }
            if (c in 'a'..'z' || c in 'A'..'Z' || c in '0'..'9' || LINK_ENCODE_SAFE.indexOf(c) >= 0) {
                sb.append(c); i++; continue
            }
            val cp = cpAt(url, i)
            for (b in String(Character.toChars(cp)).toByteArray(Charsets.UTF_8))
                sb.append('%').append("%02X".format(b.toInt() and 0xFF))
            i += Character.charCount(cp)
        }
        return sb.toString()
    }

    private fun buildBacktickRuns(src: String): Map<Int, Int> {
        val result = HashMap<Int, Int>()
        var pos = 0
        while (true) {
            val start = src.indexOf('`', pos)
            if (start < 0) break
            var end = start + 1
            while (end < src.length && src[end] == '`') end++
            result[end - start] = start // 同じ長さなら最後の位置が勝つ（markdown-it と同じ）
            pos = end
        }
        return result
    }

    // ---- 強調マッチング（markdown-it の emphasis.js をそのまま移植）----

    private fun processDelimiters(delimiters: List<Delim>) {
        val openersBottom = HashMap<Char, IntArray>()
        val max = delimiters.size
        if (max == 0) return
        var headerIdx = 0
        var lastTokenIdx = -2
        val jumps = IntArray(max)

        for (closerIdx in 0 until max) {
            val closer = delimiters[closerIdx]
            if (delimiters[headerIdx].marker != closer.marker || lastTokenIdx != closer.token - 1) headerIdx = closerIdx
            lastTokenIdx = closer.token
            if (!closer.close) continue

            val bottom = openersBottom.getOrPut(closer.marker) { IntArray(6) { -1 } }
            val minOpenerIdx = bottom[(if (closer.open) 3 else 0) + closer.length % 3]
            var openerIdx = headerIdx - jumps[headerIdx] - 1
            var newMinOpenerIdx = openerIdx

            while (openerIdx > minOpenerIdx) {
                val opener = delimiters[openerIdx]
                if (opener.marker == closer.marker && opener.open && opener.end < 0) {
                    var isOddMatch = false
                    if (opener.close || closer.open) {
                        if ((opener.length + closer.length) % 3 == 0) {
                            if (opener.length % 3 != 0 || closer.length % 3 != 0) isOddMatch = true
                        }
                    }
                    if (!isOddMatch) {
                        val lastJump = if (openerIdx > 0 && !delimiters[openerIdx - 1].open) jumps[openerIdx - 1] + 1 else 0
                        jumps[closerIdx] = closerIdx - openerIdx + lastJump
                        jumps[openerIdx] = lastJump
                        closer.open = false
                        opener.end = closerIdx
                        opener.close = false
                        newMinOpenerIdx = -1
                        lastTokenIdx = -2
                        break
                    }
                }
                openerIdx -= jumps[openerIdx] + 1
            }
            if (newMinOpenerIdx != -1) {
                bottom[(if (closer.open) 3 else 0) + closer.length % 3] = newMinOpenerIdx
            }
        }
    }

    private fun emphasisPostProcess(st: State) {
        val max = st.delims.size
        var i = max - 1
        while (i >= 0) {
            val startDelim = st.delims[i]
            if ((startDelim.marker != '_' && startDelim.marker != '*') || startDelim.end == -1) { i--; continue }
            val endDelim = st.delims[startDelim.end]
            val isStrong = i > 0 &&
                st.delims[i - 1].end == startDelim.end + 1 &&
                st.delims[i - 1].marker == startDelim.marker &&
                st.delims[i - 1].token == startDelim.token - 1 &&
                startDelim.end + 1 < max &&
                st.delims[startDelim.end + 1].token == endDelim.token + 1
            st.tokens[startDelim.token].apply { type = if (isStrong) "strong_open" else "em_open"; content = "" }
            st.tokens[endDelim.token].apply { type = if (isStrong) "strong_close" else "em_close"; content = "" }
            if (isStrong) {
                st.tokens[st.delims[i - 1].token].content = ""
                st.tokens[st.delims[startDelim.end + 1].token].content = ""
                i--
            }
            i--
        }
    }

    private fun strikePostProcess(st: State) {
        for (i in st.delims.indices.reversed()) {
            val startDelim = st.delims[i]
            if (startDelim.marker != '~' || startDelim.end == -1) continue
            val endDelim = st.delims[startDelim.end]
            st.tokens[startDelim.token].apply { type = "s_open"; content = "" }
            st.tokens[endDelim.token].apply { type = "s_close"; content = "" }
        }
    }

    // ---- markdown-it-cjk-friendly の scanDelims 上書きを移植 ----
    // * と _ で挙動が異なる点に注意：CJK 補正は canSplitWord（= マーカーが *）のときのみ適用され、
    // _ は markdown-it 既定どおり「前後が標点記号」でのみ開閉できる。

    private fun scanDelims(st: State, start: Int, canSplitWord: Boolean): Scanned {
        val marker = st.src[start]
        val (lastCp, lastIndex) = getLastCp(st.src, start)
        var lastMainChar = lastCp
        var twoPrevChar: Int? = null
        if (isNonEmojiGeneralUseVS(lastCp)) {
            val two = getLastCp(st.src, lastIndex).first
            twoPrevChar = two
            if (!isZs(two)) lastMainChar = two
        }

        var pos = start + 1
        while (pos < st.posMax && st.src[pos] == marker) pos++
        val count = pos - start
        val nextChar = if (pos < st.posMax) cpAt(st.src, pos) else 32

        val isLastWhiteSpace = isMdWhiteSpace(lastMainChar)
        val isNextWhiteSpace = isMdWhiteSpace(nextChar)
        if (isLastWhiteSpace || isNextWhiteSpace) return Scanned(!isNextWhiteSpace, !isLastWhiteSpace, count)

        val isLastPunctChar = isMdAsciiPunct(lastMainChar) || isPunctChar(lastMainChar)
        val isNextPunctChar = isMdAsciiPunct(nextChar) || isPunctChar(nextChar)
        var leftFlanking = isLastPunctChar
        var rightFlanking = isNextPunctChar
        if (canSplitWord) {
            val isEitherCjkChar = isNextCjk(nextChar) ||
                (if (twoPrevChar != null) is2PreviousCjk(twoPrevChar, lastCp) else isPreviousCjk(lastMainChar))
            leftFlanking = leftFlanking || isEitherCjkChar || !isNextPunctChar
            rightFlanking = rightFlanking || isEitherCjkChar || !isLastPunctChar
        }
        return Scanned(leftFlanking, rightFlanking, count)
    }

    /** start の直前のコードポイントとその開始位置。先頭なら（空白, -1）。 */
    private fun getLastCp(s: String, start: Int): Pair<Int, Int> {
        if (start <= 0) return 32 to -1
        val last = s[start - 1]
        if (Character.isLowSurrogate(last) && start >= 2 && Character.isHighSurrogate(s[start - 2]))
            return Character.toCodePoint(s[start - 2], last) to start - 2
        return last.code to start - 1
    }

    /** 位置 pos のコードポイント（代理対は結合して返す）。pos が末尾なら 32（空白）。 */
    private fun cpAt(s: String, pos: Int): Int {
        if (pos >= s.length) return 32
        val c = s[pos]
        if (Character.isHighSurrogate(c) && pos + 1 < s.length && Character.isLowSurrogate(s[pos + 1]))
            return Character.toCodePoint(c, s[pos + 1])
        return c.code
    }

    // ---- フラットなトークン列を AST に変換 ----

    private fun buildTree(tokens: List<Tok>): List<MdInline> {
        val root = ArrayList<MdInline>()
        val stack = ArrayDeque<MutableList<MdInline>>()
        stack.addLast(root)
        for (tok in tokens) {
            when (tok.type) {
                "softbreak" -> stack.last().add(MdSoftBreak)
                "hardbreak" -> stack.last().add(MdHardBreak)
                "code" -> stack.last().add(MdCodeSpan(tok.content))
                "em_open", "strong_open", "s_open", "link_open" -> {
                    val node = when (tok.type) {
                        "em_open" -> MdEm()
                        "strong_open" -> MdStrong()
                        "s_open" -> MdStrike()
                        else -> MdLink(tok.url ?: "", tok.title)
                    }
                    stack.last().add(node)
                    stack.addLast(
                        when (node) {
                            is MdEm -> node.children
                            is MdStrong -> node.children
                            is MdStrike -> node.children
                            is MdLink -> node.children
                            else -> error("unreachable")
                        }
                    )
                }
                "em_close", "strong_close", "s_close", "link_close" -> stack.removeLast()
                else -> appendText(stack.last(), tok.content)
            }
        }
        return root
    }

    private fun appendText(list: MutableList<MdInline>, text: String) {
        if (text.isEmpty()) return
        val last = list.lastOrNull()
        if (last is MdText) last.value += text else list.add(MdText(text))
    }

    // ====================================================================
    // Unicode ユーティリティ（markdown-it の is_* と get-east-asian-width を移植）
    // ====================================================================

    private fun isMdWhiteSpace(code: Int) =
        code in 8192..8202 || code == 9 || code == 10 || code == 11 || code == 12 || code == 13 ||
            code == 32 || code == 160 || code == 5760 || code == 8239 || code == 8287 || code == 12288

    private fun isMdAsciiPunct(code: Int) =
        code in 33..47 || code == 58 || code == 59 || code in 60..64 || code in 91..96 || code in 123..126

    private fun isPunctChar(code: Int): Boolean = when (Character.getType(code).toByte()) {
        Character.OTHER_PUNCTUATION, Character.START_PUNCTUATION, Character.END_PUNCTUATION,
        Character.CONNECTOR_PUNCTUATION, Character.DASH_PUNCTUATION, Character.FINAL_QUOTE_PUNCTUATION,
        Character.INITIAL_QUOTE_PUNCTUATION, Character.MATH_SYMBOL, Character.CURRENCY_SYMBOL,
        Character.MODIFIER_SYMBOL, Character.OTHER_SYMBOL -> true
        else -> false
    }

    private fun isZs(code: Int) = Character.getType(code).toByte() == Character.SPACE_SEPARATOR

    // ---- CJK 判定（markdown-it-cjk-friendly の isCjkBase 等を移植）----

    /** 平坦な [start, end] ペア配列に cp が含まれるか（二分探索）。 */
    private fun isInRange(ranges: IntArray, cp: Int): Boolean {
        var lo = 0
        var hi = ranges.size / 2 - 1
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            when {
                cp < ranges[mid * 2] -> hi = mid - 1
                cp > ranges[mid * 2 + 1] -> lo = mid + 1
                else -> return true
            }
        }
        return false
    }

    /** isCjkBase(uc) の移植。null は「保留（IVS / ambiguous）」を意味し、呼び出し側でフォールバックする（JS と同じ）。 */
    private fun isCjkBase(uc: Int): Boolean? {
        if (uc < 4352) return false
        // getCategory の判定順：ambiguous → fullwidth → halfwidth → narrow → wide → neutral
        if (isInRange(eawAmbiguous, uc)) return null
        if (isInRange(eawFullwidth, uc)) return true
        if (isInRange(eawHalfwidth, uc)) return true
        if (isInRange(eawNarrow, uc)) return false
        if (isInRange(eawWide, uc)) return !isInRange(eawEmojiInWide, uc) // wide → !isEmoji(uc)
        return isInRange(eawHangulNeutral, uc) // neutral → /^\p{sc=Hangul}/
    }

    private fun isNextCjk(uc: Int) = isCjkBase(uc) ?: false

    private fun isPreviousCjk(uc: Int) = isCjkBase(uc) ?: (uc in 917760..917999)

    private fun is2PreviousCjk(uc: Int, prev: Int) =
        isCjkBase(uc) ?: (prev == 65025 && (uc == 8216 || uc == 8217 || uc == 8220 || uc == 8221))

    private fun isNonEmojiGeneralUseVS(uc: Int) = uc in 0xFE00..0xFE0E

    // get-east-asian-width の lookup-data.js を移植した [start, end] の平坦な配列。
    private val eawAmbiguous = intArrayOf(
        0x00A1, 0x00A1, 0x00A4, 0x00A4, 0x00A7, 0x00A8, 0x00AA, 0x00AA, 0x00AD, 0x00AE,
        0x00B0, 0x00B4, 0x00B6, 0x00BA, 0x00BC, 0x00BF, 0x00C6, 0x00C6, 0x00D0, 0x00D0,
        0x00D7, 0x00D8, 0x00DE, 0x00E1, 0x00E6, 0x00E6, 0x00E8, 0x00EA, 0x00EC, 0x00ED,
        0x00F0, 0x00F0, 0x00F2, 0x00F3, 0x00F7, 0x00FA, 0x00FC, 0x00FC, 0x00FE, 0x00FE,
        0x0101, 0x0101, 0x0111, 0x0111, 0x0113, 0x0113, 0x011B, 0x011B, 0x0126, 0x0127,
        0x012B, 0x012B, 0x0131, 0x0133, 0x0138, 0x0138, 0x013F, 0x0142, 0x0144, 0x0144,
        0x0148, 0x014B, 0x014D, 0x014D, 0x0152, 0x0153, 0x0166, 0x0167, 0x016B, 0x016B,
        0x01CE, 0x01CE, 0x01D0, 0x01D0, 0x01D2, 0x01D2, 0x01D4, 0x01D4, 0x01D6, 0x01D6,
        0x01D8, 0x01D8, 0x01DA, 0x01DA, 0x01DC, 0x01DC, 0x0251, 0x0251, 0x0261, 0x0261,
        0x02C4, 0x02C4, 0x02C7, 0x02C7, 0x02C9, 0x02CB, 0x02CD, 0x02CD, 0x02D0, 0x02D0,
        0x02D8, 0x02DB, 0x02DD, 0x02DD, 0x02DF, 0x02DF, 0x0300, 0x036F, 0x0391, 0x03A1,
        0x03A3, 0x03A9, 0x03B1, 0x03C1, 0x03C3, 0x03C9, 0x0401, 0x0401, 0x0410, 0x044F,
        0x0451, 0x0451, 0x2010, 0x2010, 0x2013, 0x2016, 0x2018, 0x2019, 0x201C, 0x201D,
        0x2020, 0x2022, 0x2024, 0x2027, 0x2030, 0x2030, 0x2032, 0x2033, 0x2035, 0x2035,
        0x203B, 0x203B, 0x203E, 0x203E, 0x2074, 0x2074, 0x207F, 0x207F, 0x2081, 0x2084,
        0x20AC, 0x20AC, 0x2103, 0x2103, 0x2105, 0x2105, 0x2109, 0x2109, 0x2113, 0x2113,
        0x2116, 0x2116, 0x2121, 0x2122, 0x2126, 0x2126, 0x212B, 0x212B, 0x2153, 0x2154,
        0x215B, 0x215E, 0x2160, 0x216B, 0x2170, 0x2179, 0x2189, 0x2189, 0x2190, 0x2199,
        0x21B8, 0x21B9, 0x21D2, 0x21D2, 0x21D4, 0x21D4, 0x21E7, 0x21E7, 0x2200, 0x2200,
        0x2202, 0x2203, 0x2207, 0x2208, 0x220B, 0x220B, 0x220F, 0x220F, 0x2211, 0x2211,
        0x2215, 0x2215, 0x221A, 0x221A, 0x221D, 0x2220, 0x2223, 0x2223, 0x2225, 0x2225,
        0x2227, 0x222C, 0x222E, 0x222E, 0x2234, 0x2237, 0x223C, 0x223D, 0x2248, 0x2248,
        0x224C, 0x224C, 0x2252, 0x2252, 0x2260, 0x2261, 0x2264, 0x2267, 0x226A, 0x226B,
        0x226E, 0x226F, 0x2282, 0x2283, 0x2286, 0x2287, 0x2295, 0x2295, 0x2299, 0x2299,
        0x22A5, 0x22A5, 0x22BF, 0x22BF, 0x2312, 0x2312, 0x2460, 0x24E9, 0x24EB, 0x254B,
        0x2550, 0x2573, 0x2580, 0x258F, 0x2592, 0x2595, 0x25A0, 0x25A1, 0x25A3, 0x25A9,
        0x25B2, 0x25B3, 0x25B6, 0x25B7, 0x25BC, 0x25BD, 0x25C0, 0x25C1, 0x25C6, 0x25C8,
        0x25CB, 0x25CB, 0x25CE, 0x25D1, 0x25E2, 0x25E5, 0x25EF, 0x25EF, 0x2605, 0x2606,
        0x2609, 0x2609, 0x260E, 0x260F, 0x261C, 0x261C, 0x261E, 0x261E, 0x2640, 0x2640,
        0x2642, 0x2642, 0x2660, 0x2661, 0x2663, 0x2665, 0x2667, 0x266A, 0x266C, 0x266D,
        0x266F, 0x266F, 0x269E, 0x269F, 0x26BF, 0x26BF, 0x26C6, 0x26CD, 0x26CF, 0x26D3,
        0x26D5, 0x26E1, 0x26E3, 0x26E3, 0x26E8, 0x26E9, 0x26EB, 0x26F1, 0x26F4, 0x26F4,
        0x26F6, 0x26F9, 0x26FB, 0x26FC, 0x26FE, 0x26FF, 0x273D, 0x273D, 0x2776, 0x277F,
        0x2B56, 0x2B59, 0x3248, 0x324F, 0xE000, 0xF8FF, 0xFE00, 0xFE0F, 0xFFFD, 0xFFFD,
        0x1F100, 0x1F10A, 0x1F110, 0x1F12D, 0x1F130, 0x1F169, 0x1F170, 0x1F18D, 0x1F18F, 0x1F190,
        0x1F19B, 0x1F1AC, 0xE0100, 0xE01EF, 0xF0000, 0xFFFFD, 0x100000, 0x10FFFD,
    )

    private val eawFullwidth = intArrayOf(
        0x3000, 0x3000, 0xFF01, 0xFF60, 0xFFE0, 0xFFE6,
    )

    private val eawHalfwidth = intArrayOf(
        0x20A9, 0x20A9, 0xFF61, 0xFFBE, 0xFFC2, 0xFFC7, 0xFFCA, 0xFFCF, 0xFFD2, 0xFFD7,
        0xFFDA, 0xFFDC, 0xFFE8, 0xFFEE,
    )

    private val eawNarrow = intArrayOf(
        0x0020, 0x007E, 0x00A2, 0x00A3, 0x00A5, 0x00A6, 0x00AC, 0x00AC, 0x00AF, 0x00AF,
        0x27E6, 0x27ED, 0x2985, 0x2986,
    )

    private val eawWide = intArrayOf(
        0x1100, 0x115F, 0x231A, 0x231B, 0x2329, 0x232A, 0x23E9, 0x23EC, 0x23F0, 0x23F0,
        0x23F3, 0x23F3, 0x25FD, 0x25FE, 0x2614, 0x2615, 0x2630, 0x2637, 0x2648, 0x2653,
        0x267F, 0x267F, 0x268A, 0x268F, 0x2693, 0x2693, 0x26A1, 0x26A1, 0x26AA, 0x26AB,
        0x26BD, 0x26BE, 0x26C4, 0x26C5, 0x26CE, 0x26CE, 0x26D4, 0x26D4, 0x26EA, 0x26EA,
        0x26F2, 0x26F3, 0x26F5, 0x26F5, 0x26FA, 0x26FA, 0x26FD, 0x26FD, 0x2705, 0x2705,
        0x270A, 0x270B, 0x2728, 0x2728, 0x274C, 0x274C, 0x274E, 0x274E, 0x2753, 0x2755,
        0x2757, 0x2757, 0x2795, 0x2797, 0x27B0, 0x27B0, 0x27BF, 0x27BF, 0x2B1B, 0x2B1C,
        0x2B50, 0x2B50, 0x2B55, 0x2B55, 0x2E80, 0x2E99, 0x2E9B, 0x2EF3, 0x2F00, 0x2FD5,
        0x2FF0, 0x2FFF, 0x3001, 0x303E, 0x3041, 0x3096, 0x3099, 0x30FF, 0x3105, 0x312F,
        0x3131, 0x318E, 0x3190, 0x31E5, 0x31EF, 0x321E, 0x3220, 0x3247, 0x3250, 0xA48C,
        0xA490, 0xA4C6, 0xA960, 0xA97C, 0xAC00, 0xD7A3, 0xF900, 0xFAFF, 0xFE10, 0xFE19,
        0xFE30, 0xFE52, 0xFE54, 0xFE66, 0xFE68, 0xFE6B, 0x16FE0, 0x16FE4, 0x16FF0, 0x16FF6,
        0x17000, 0x18CD5, 0x18CFF, 0x18D1E, 0x18D80, 0x18DF2, 0x1AFF0, 0x1AFF3, 0x1AFF5, 0x1AFFB,
        0x1AFFD, 0x1AFFE, 0x1B000, 0x1B122, 0x1B132, 0x1B132, 0x1B150, 0x1B152, 0x1B155, 0x1B155,
        0x1B164, 0x1B167, 0x1B170, 0x1B2FB, 0x1D300, 0x1D356, 0x1D360, 0x1D376, 0x1F004, 0x1F004,
        0x1F0CF, 0x1F0CF, 0x1F18E, 0x1F18E, 0x1F191, 0x1F19A, 0x1F200, 0x1F202, 0x1F210, 0x1F23B,
        0x1F240, 0x1F248, 0x1F250, 0x1F251, 0x1F260, 0x1F265, 0x1F300, 0x1F320, 0x1F32D, 0x1F335,
        0x1F337, 0x1F37C, 0x1F37E, 0x1F393, 0x1F3A0, 0x1F3CA, 0x1F3CF, 0x1F3D3, 0x1F3E0, 0x1F3F0,
        0x1F3F4, 0x1F3F4, 0x1F3F8, 0x1F43E, 0x1F440, 0x1F440, 0x1F442, 0x1F4FC, 0x1F4FF, 0x1F53D,
        0x1F54B, 0x1F54E, 0x1F550, 0x1F567, 0x1F57A, 0x1F57A, 0x1F595, 0x1F596, 0x1F5A4, 0x1F5A4,
        0x1F5FB, 0x1F64F, 0x1F680, 0x1F6C5, 0x1F6CC, 0x1F6CC, 0x1F6D0, 0x1F6D2, 0x1F6D5, 0x1F6D8,
        0x1F6DC, 0x1F6DF, 0x1F6EB, 0x1F6EC, 0x1F6F4, 0x1F6FC, 0x1F7E0, 0x1F7EB, 0x1F7F0, 0x1F7F0,
        0x1F90C, 0x1F93A, 0x1F93C, 0x1F945, 0x1F947, 0x1F9FF, 0x1FA70, 0x1FA7C, 0x1FA80, 0x1FA8A,
        0x1FA8E, 0x1FAC6, 0x1FAC8, 0x1FAC8, 0x1FACD, 0x1FADC, 0x1FADF, 0x1FAEA, 0x1FAEF, 0x1FAF8,
        0x20000, 0x2FFFD, 0x30000, 0x3FFFD,
    )

    private val eawEmojiInWide = intArrayOf(
        0x231A, 0x231B, 0x23E9, 0x23EC, 0x23F0, 0x23F0, 0x23F3, 0x23F3, 0x25FD, 0x25FE,
        0x2614, 0x2615, 0x2648, 0x2653, 0x267F, 0x267F, 0x2693, 0x2693, 0x26A1, 0x26A1,
        0x26AA, 0x26AB, 0x26BD, 0x26BE, 0x26C4, 0x26C5, 0x26CE, 0x26CE, 0x26D4, 0x26D4,
        0x26EA, 0x26EA, 0x26F2, 0x26F3, 0x26F5, 0x26F5, 0x26FA, 0x26FA, 0x26FD, 0x26FD,
        0x2705, 0x2705, 0x270A, 0x270B, 0x2728, 0x2728, 0x274C, 0x274C, 0x274E, 0x274E,
        0x2753, 0x2755, 0x2757, 0x2757, 0x2795, 0x2797, 0x27B0, 0x27B0, 0x27BF, 0x27BF,
        0x2B1B, 0x2B1C, 0x2B50, 0x2B50, 0x2B55, 0x2B55, 0x1F004, 0x1F004, 0x1F0CF, 0x1F0CF,
        0x1F18E, 0x1F18E, 0x1F191, 0x1F19A, 0x1F201, 0x1F201, 0x1F21A, 0x1F21A, 0x1F22F, 0x1F22F,
        0x1F232, 0x1F236, 0x1F238, 0x1F23A, 0x1F250, 0x1F251, 0x1F300, 0x1F320, 0x1F32D, 0x1F335,
        0x1F337, 0x1F37C, 0x1F37E, 0x1F393, 0x1F3A0, 0x1F3CA, 0x1F3CF, 0x1F3D3, 0x1F3E0, 0x1F3F0,
        0x1F3F4, 0x1F3F4, 0x1F3F8, 0x1F43E, 0x1F440, 0x1F440, 0x1F442, 0x1F4FC, 0x1F4FF, 0x1F53D,
        0x1F54B, 0x1F54E, 0x1F550, 0x1F567, 0x1F57A, 0x1F57A, 0x1F595, 0x1F596, 0x1F5A4, 0x1F5A4,
        0x1F5FB, 0x1F64F, 0x1F680, 0x1F6C5, 0x1F6CC, 0x1F6CC, 0x1F6D0, 0x1F6D2, 0x1F6D5, 0x1F6D7,
        0x1F6DD, 0x1F6DF, 0x1F6EB, 0x1F6EC, 0x1F6F4, 0x1F6FC, 0x1F7E0, 0x1F7EB, 0x1F7F0, 0x1F7F0,
        0x1F90C, 0x1F93A, 0x1F93C, 0x1F945, 0x1F947, 0x1F9FF, 0x1FA70, 0x1FA74, 0x1FA78, 0x1FA7C,
        0x1FA80, 0x1FA86, 0x1FA90, 0x1FAAC, 0x1FAB0, 0x1FABA, 0x1FAC0, 0x1FAC5, 0x1FAD0, 0x1FAD9,
        0x1FAE0, 0x1FAE7, 0x1FAF0, 0x1FAF6,
    )

    private val eawHangulNeutral = intArrayOf(
        0x1160, 0x11FF, 0xD7B0, 0xD7C6, 0xD7CB, 0xD7FB,
    )
}
