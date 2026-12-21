package com.zaslon.zasdict.ui

import com.zaslon.zasdict.ui.theme.ZasSpace
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.zaslon.zasdict.domain.MdAlign
import com.zaslon.zasdict.domain.MdCodeBlock
import com.zaslon.zasdict.domain.MdCodeSpan
import com.zaslon.zasdict.domain.MdEm
import com.zaslon.zasdict.domain.MdHardBreak
import com.zaslon.zasdict.domain.MdHeading
import com.zaslon.zasdict.domain.MdInline
import com.zaslon.zasdict.domain.MdLink
import com.zaslon.zasdict.domain.MdList
import com.zaslon.zasdict.domain.MdNode
import com.zaslon.zasdict.domain.MdParagraph
import com.zaslon.zasdict.domain.MdQuote
import com.zaslon.zasdict.domain.MdSoftBreak
import com.zaslon.zasdict.domain.MdStrike
import com.zaslon.zasdict.domain.MdStrong
import com.zaslon.zasdict.domain.MdTable
import com.zaslon.zasdict.domain.MdText
import com.zaslon.zasdict.domain.MdThematicBreak
import com.zaslon.zasdict.ui.theme.ZasTheme

/** MarkdownParser.parse の結果を描画する。文字の大きさ・UI 倍率はテーマの密度に乗っているので、ここでは sp/dp をそのまま使う。 */
@Composable
fun MarkdownView(blocks: List<MdNode>, modifier: Modifier = Modifier) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(ZasSpace.s8)) {
        MdBlockList(blocks)
    }
}

@Composable
private fun MdBlockList(blocks: List<MdNode>) {
    for (node in blocks) {
        when (node) {
            is MdParagraph -> MdInlineText(node.inlines, MaterialTheme.typography.bodyMedium)
            is MdHeading -> MdInlineText(
                node.inlines,
                when (node.level) {
                    1 -> MaterialTheme.typography.headlineSmall
                    2 -> MaterialTheme.typography.titleMedium
                    else -> MaterialTheme.typography.titleSmall
                },
                modifier = Modifier.padding(top = if (node.level <= 2) ZasSpace.s8 else ZasSpace.s4)
            )
            is MdCodeBlock -> Box(
                Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .border(1.dp, ZasTheme.colors.border)
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = ZasSpace.of(10), vertical = ZasSpace.of(6))
            ) {
                Text(
                    node.text.trimEnd('\n'),
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                    softWrap = false
                )
            }
            is MdQuote -> Row(Modifier.height(IntrinsicSize.Min)) {
                Box(Modifier.width(3.dp).fillMaxHeight().background(ZasTheme.colors.border))
                Column(
                    Modifier.padding(start = 11.dp).weight(1f),
                    verticalArrangement = Arrangement.spacedBy(ZasSpace.s8)
                ) { MdBlockList(node.blocks) }
            }
            is MdList -> Column(verticalArrangement = Arrangement.spacedBy(ZasSpace.s4)) {
                node.items.forEachIndexed { i, item ->
                    Row {
                        Text(
                            if (node.ordered) "${node.start + i}." else "•",
                            style = MaterialTheme.typography.bodyMedium,
                            color = ZasTheme.colors.textSecondary,
                            modifier = Modifier.width(if (node.ordered) 28.dp else 18.dp)
                        )
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(ZasSpace.s4)) { MdBlockList(item) }
                    }
                }
            }
            MdThematicBreak -> Box(
                Modifier.padding(vertical = ZasSpace.s8).fillMaxWidth().height(1.dp).background(ZasTheme.colors.border)
            )
            is MdTable -> MdTableView(node)
        }
    }
}

@Composable
private fun MdInlineText(inlines: List<MdInline>, style: TextStyle, modifier: Modifier = Modifier, textAlign: TextAlign? = null) {
    val text = mdAnnotated(inlines)
    Text(text, style = style, modifier = modifier, textAlign = textAlign, color = MaterialTheme.colorScheme.onSurface)
}

@Composable
private fun mdAnnotated(inlines: List<MdInline>): AnnotatedString {
    val codeBackground = MaterialTheme.colorScheme.surfaceVariant
    val linkColor = ZasTheme.colors.accent
    return buildAnnotatedString { appendInlines(inlines, codeBackground, linkColor) }
}

private fun AnnotatedString.Builder.appendInlines(inlines: List<MdInline>, codeBackground: Color, linkColor: Color) {
    for (node in inlines) {
        when (node) {
            is MdText -> append(node.value)
            // HTML と同じく改行は空白扱い。
            MdSoftBreak -> append(' ')
            MdHardBreak -> append('\n')
            is MdCodeSpan -> withStyle(SpanStyle(fontFamily = FontFamily.Monospace, background = codeBackground)) { append(node.value) }
            is MdStrong -> withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { appendInlines(node.children, codeBackground, linkColor) }
            is MdEm -> withStyle(SpanStyle(fontStyle = FontStyle.Italic)) { appendInlines(node.children, codeBackground, linkColor) }
            is MdStrike -> withStyle(SpanStyle(textDecoration = TextDecoration.LineThrough)) { appendInlines(node.children, codeBackground, linkColor) }
            is MdLink -> {
                // 凡例は辞書ファイル由来で誰が書いたか分からないため、ブラウザ・メーラー以外へは飛ばさない。
                val scheme = node.url.substringBefore(':', "").lowercase()
                if (scheme == "http" || scheme == "https" || scheme == "mailto") {
                    val styles = TextLinkStyles(SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline))
                    withLink(LinkAnnotation.Url(node.url, styles)) { appendInlines(node.children, codeBackground, linkColor) }
                } else {
                    withStyle(SpanStyle(color = linkColor)) { appendInlines(node.children, codeBackground, linkColor) }
                }
            }
        }
    }
}

/**
 * GFM 表。列幅は各列で最も広いセルの内容幅（上限あり）、行の高さは行内で最も高いセルに揃える。
 * 画面より広い表は横にスクロールする。
 */
@Composable
private fun MdTableView(table: MdTable) {
    val line = ZasTheme.colors.border
    val rows = listOf(table.head) + table.body
    val columnCount = table.aligns.size
    Box(Modifier.horizontalScroll(rememberScrollState())) {
        Layout(
            modifier = Modifier.border(1.dp, line),
            content = {
                rows.forEachIndexed { r, row ->
                    row.forEachIndexed { c, cell ->
                        val align = when (table.aligns[c]) {
                            MdAlign.CENTER -> TextAlign.Center
                            MdAlign.RIGHT -> TextAlign.End
                            else -> TextAlign.Start
                        }
                        Box(Modifier.border(0.5.dp, line).padding(horizontal = 9.dp, vertical = ZasSpace.s4)) {
                            MdInlineText(
                                cell,
                                if (r == 0) MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold)
                                else MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.fillMaxWidth(),
                                textAlign = align
                            )
                        }
                    }
                }
            }
        ) { measurables, _ ->
            val maxCell = 280.dp.roundToPx()
            val widths = IntArray(columnCount)
            measurables.forEachIndexed { i, m ->
                val c = i % columnCount
                widths[c] = maxOf(widths[c], minOf(maxCell, m.maxIntrinsicWidth(Constraints.Infinity)))
            }
            val heights = IntArray(rows.size)
            measurables.forEachIndexed { i, m ->
                val r = i / columnCount
                heights[r] = maxOf(heights[r], m.minIntrinsicHeight(widths[i % columnCount]))
            }
            val placeables = measurables.mapIndexed { i, m ->
                m.measure(Constraints.fixed(widths[i % columnCount], heights[i / columnCount]))
            }
            layout(widths.sum(), heights.sum()) {
                var y = 0
                for (r in rows.indices) {
                    var x = 0
                    for (c in 0 until columnCount) {
                        placeables[r * columnCount + c].place(x, y)
                        x += widths[c]
                    }
                    y += heights[r]
                }
            }
        }
    }
}
