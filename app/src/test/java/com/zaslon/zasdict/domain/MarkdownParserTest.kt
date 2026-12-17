package com.zaslon.zasdict.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 構文木を markdown-it の出力に近い HTML へ写して比べる（属性の順や改行は簡略化している）。
 * 期待値は CommonMark / markdown-it の挙動で、ZasDictWin の MarkdownParserTests と同じ。
 * リストは緩い・締まったの区別を持たないので常に <p> を出す。
 */
class MarkdownParserTest {

    private fun html(markdown: String?): String = StringBuilder().also { blocks(it, MarkdownParser.parse(markdown)) }.toString()

    /** 1 段落だけになる入力のインライン部分。 */
    private fun inline(markdown: String): String {
        val nodes = MarkdownParser.parse(markdown)
        assertEquals(1, nodes.size)
        return StringBuilder().also { inlines(it, (nodes[0] as MdParagraph).inlines) }.toString()
    }

    private fun blocks(sb: StringBuilder, nodes: List<MdNode>) {
        for (node in nodes) {
            when (node) {
                is MdParagraph -> { sb.append("<p>"); inlines(sb, node.inlines); sb.append("</p>") }
                is MdHeading -> { sb.append("<h${node.level}>"); inlines(sb, node.inlines); sb.append("</h${node.level}>") }
                is MdCodeBlock -> sb.append("<pre>").append(node.text).append("</pre>")
                is MdQuote -> { sb.append("<blockquote>"); blocks(sb, node.blocks); sb.append("</blockquote>") }
                MdThematicBreak -> sb.append("<hr>")
                is MdList -> {
                    sb.append(if (node.ordered) (if (node.start == 1) "<ol>" else "<ol start=\"${node.start}\">") else "<ul>")
                    for (item in node.items) { sb.append("<li>"); blocks(sb, item); sb.append("</li>") }
                    sb.append(if (node.ordered) "</ol>" else "</ul>")
                }
                is MdTable -> {
                    sb.append("<table>")
                    row(sb, node.head, node.aligns, "th")
                    for (r in node.body) row(sb, r, node.aligns, "td")
                    sb.append("</table>")
                }
            }
        }
    }

    private fun row(sb: StringBuilder, cells: List<List<MdInline>>, aligns: List<MdAlign>, tag: String) {
        sb.append("<tr>")
        for ((i, cell) in cells.withIndex()) {
            val align = if (aligns[i] == MdAlign.NONE) "" else " align=\"${aligns[i].name.lowercase()}\""
            sb.append("<$tag$align>")
            inlines(sb, cell)
            sb.append("</$tag>")
        }
        sb.append("</tr>")
    }

    private fun inlines(sb: StringBuilder, nodes: List<MdInline>) {
        for (node in nodes) {
            when (node) {
                is MdText -> sb.append(node.value)
                MdSoftBreak -> sb.append('\n')
                MdHardBreak -> sb.append("<br>")
                is MdCodeSpan -> sb.append("<code>").append(node.value).append("</code>")
                is MdEm -> { sb.append("<em>"); inlines(sb, node.children); sb.append("</em>") }
                is MdStrong -> { sb.append("<strong>"); inlines(sb, node.children); sb.append("</strong>") }
                is MdStrike -> { sb.append("<s>"); inlines(sb, node.children); sb.append("</s>") }
                is MdLink -> {
                    sb.append("<a href=\"${node.url}\"").append(if (node.title == null) "" else " title=\"${node.title}\"").append('>')
                    inlines(sb, node.children)
                    sb.append("</a>")
                }
            }
        }
    }

    private fun checkInline(vararg cases: Pair<String, String>) = cases.forEach { (md, expected) -> assertEquals(md, expected, inline(md)) }
    private fun checkHtml(vararg cases: Pair<String, String>) = cases.forEach { (md, expected) -> assertEquals(md, expected, html(md)) }

    // ---- インライン ----

    @Test fun emphasis() = checkInline(
        "*a* **b** ***c***" to "<em>a</em> <strong>b</strong> <em><strong>c</strong></em>",
        "_a_ __b__" to "<em>a</em> <strong>b</strong>",
        "snake_case_word" to "snake_case_word",
        "**a *b* c**" to "<strong>a <em>b</em> c</strong>",
        "*unclosed" to "*unclosed",
        "~~del~~ ~one~" to "<s>del</s> ~one~",
    )

    @Test fun emphasisNextToCjk() = checkInline(
        "これは**強調**です" to "これは<strong>強調</strong>です",
        // 素の CommonMark では、約物（」）の直後で和文が続く ** は閉じにならない。CJK 対応でここが効く。
        "**「強調」**の" to "<strong>「強調」</strong>の",
        "見出し：*斜体*、次" to "見出し：<em>斜体</em>、次",
    )

    @Test fun codeSpan() = checkInline(
        "`code *x*`" to "<code>code *x*</code>",
        "`` a ` b ``" to "<code>a ` b</code>",
        "`a\nb`" to "<code>a b</code>",
        "`unclosed" to "`unclosed",
    )

    @Test fun escapesAndBreaks() = checkInline(
        "\\*not em\\*" to "*not em*",
        "\\a" to "\\a",
        "a  \nb" to "a<br>b",
        "a\\\nb" to "a<br>b",
        "a\n  b" to "a\nb",
    )

    @Test fun entities() = checkInline(
        "&amp; &copy; &#65; &#x41;" to "& © A A",
        "&bogus; &amp" to "&bogus; &amp",
    )

    @Test fun links() = checkInline(
        "[t](http://x.com \"T\")" to "<a href=\"http://x.com\" title=\"T\">t</a>",
        "[*t*](u)" to "<a href=\"u\"><em>t</em></a>",
        "[t](<a b>)" to "<a href=\"a%20b\">t</a>",
        "[t](http://x.com/日本?q=%20)" to "<a href=\"http://x.com/%E6%97%A5%E6%9C%AC?q=%20\">t</a>",
        "[t](a(b)c)" to "<a href=\"a(b)c\">t</a>",
        "[t]" to "[t]",
    )

    @Test fun dangerousLinksStayAsText() = listOf(
        "[x](javascript:alert(1))", "[x](JavaScript:alert(1))", "[x](vbscript:msgbox)",
        "[x](file:///C:/Windows)", "<javascript:alert(1)>",
    ).forEach { assertEquals(it, it, inline(it)) }

    @Test fun autolinks() = checkInline(
        "<https://a.b/c>" to "<a href=\"https://a.b/c\">https://a.b/c</a>",
        "<me@x.org>" to "<a href=\"mailto:me@x.org\">me@x.org</a>",
        "<not a link>" to "<not a link>",
    )

    // ---- ブロック ----

    @Test fun headings() = checkHtml(
        "# H1\n## H2 ##\n###### H6" to "<h1>H1</h1><h2>H2</h2><h6>H6</h6>",
        "####### seven" to "<p>####### seven</p>",
        "#nospace" to "<p>#nospace</p>",
        // 閉じの # は「空白の後ろから行末まで # だけ」のときに限る。それ以外の # は見出しの中身。
        "# C# 入門" to "<h1>C# 入門</h1>",
        "# foo#" to "<h1>foo#</h1>",
        "### a ### b" to "<h3>a ### b</h3>",
        "## a ##   " to "<h2>a</h2>",
        "# #" to "<h1></h1>",
        "Title\n===\nSub\n---" to "<h1>Title</h1><h2>Sub</h2>",
    )

    @Test fun codeBlocks() = checkHtml(
        "```cs\nvar x;\n```\nafter" to "<pre>var x;\n</pre><p>after</p>",
        "~~~\na\n\nb" to "<pre>a\n\nb\n</pre>",
        "````\n```\n````" to "<pre>```\n</pre>",
        "    code\n\n    more\n\n" to "<pre>code\n\nmore\n</pre>",
    )

    @Test fun thematicBreaks() = checkHtml(
        "***" to "<hr>",
        "- - -" to "<hr>",
        "___" to "<hr>",
        "**" to "<p>**</p>",
    )

    @Test fun quoteJoinsLinesAndNests() = checkHtml(
        "> a\n> b\n>\n> > c" to "<blockquote><p>a\nb</p><blockquote><p>c</p></blockquote></blockquote>",
    )

    @Test fun lists() = checkHtml(
        "- a\n- b" to "<ul><li><p>a</p></li><li><p>b</p></li></ul>",
        "3. x\n4. y" to "<ol start=\"3\"><li><p>x</p></li><li><p>y</p></li></ol>",
        "- a\n1. b" to "<ul><li><p>a</p></li></ul><ol><li><p>b</p></li></ol>",
        "- a\n  - b" to "<ul><li><p>a</p><ul><li><p>b</p></li></ul></li></ul>",
        "- a\n\n- b" to "<ul><li><p>a</p></li><li><p>b</p></li></ul>",
        "- a\n\n  more" to "<ul><li><p>a</p><p>more</p></li></ul>",
        "- a\nlazy" to "<ul><li><p>a\nlazy</p></li></ul>",
        "*text" to "<p>*text</p>",
    )

    @Test fun blocksInterruptParagraphs() = checkHtml(
        "para\n# h" to "<p>para</p><h1>h</h1>",
        "para\n- item" to "<p>para</p><ul><li><p>item</p></li></ul>",
        "para\n> q" to "<p>para</p><blockquote><p>q</p></blockquote>",
        "para\n```\nc\n```" to "<p>para</p><pre>c\n</pre>",
        "para\n***" to "<p>para</p><hr>",
    )

    @Test fun tableAlignsAndAutocompletesShortRows() = checkHtml(
        "| a | b | c |\n|:--|--:|:-:|\n| 1 | 2 | 3 |\n| 4 |" to
            "<table><tr><th align=\"left\">a</th><th align=\"right\">b</th><th align=\"center\">c</th></tr>" +
            "<tr><td align=\"left\">1</td><td align=\"right\">2</td><td align=\"center\">3</td></tr>" +
            "<tr><td align=\"left\">4</td><td align=\"right\"></td><td align=\"center\"></td></tr></table>",
    )

    @Test fun tableEscapedPipeStaysInCell() = checkHtml("| a \\| b |\n|---|" to "<table><tr><th>a | b</th></tr></table>")

    @Test fun tableColumnCountMismatchIsAParagraph() = checkHtml("| a | b |\n|---|" to "<p>| a | b |\n|---|</p>")

    @Test fun tableInterruptsParagraphAndEndsAtBlankLine() = checkHtml(
        "text\n| a |\n|---|\n| 1 |\n\nafter" to "<p>text</p><table><tr><th>a</th></tr><tr><td>1</td></tr></table><p>after</p>",
    )

    @Test fun crLfIsTreatedAsLf() = checkHtml("# a\r\nb\r\nc" to "<h1>a</h1><p>b\nc</p>")

    @Test fun blankHasNoBlocks() = listOf(null, "", "\n \n").forEach { assertTrue(MarkdownParser.parse(it).isEmpty()) }
}
