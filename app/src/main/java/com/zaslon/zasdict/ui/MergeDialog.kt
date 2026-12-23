package com.zaslon.zasdict.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.zaslon.zasdict.data.MergeChoice
import com.zaslon.zasdict.data.MergeConflict
import com.zaslon.zasdict.data.MergeItemKind
import com.zaslon.zasdict.ui.theme.LocalEinkMode
import com.zaslon.zasdict.ui.theme.ZasSpace
import com.zaslon.zasdict.ui.theme.ZasTheme
import com.zaslon.zasdict.ui.theme.einkFocusFrame
import org.json.JSONArray
import org.json.JSONObject

/** GitHub から読み込むときに、端末と食い違う項目を並べて残す側を選ぶ画面。 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MergeDialog(
    conflicts: List<MergeConflict>,
    /** [conflicts] と同じ並び。null はまだ選んでいない。 */
    choices: List<MergeChoice?>,
    /** 統合すると閉じる、表示中の別の辞書の説明 */
    closing: String?,
    discardsUnsaved: Boolean,
    onChoose: (Int, MergeChoice) -> Unit,
    onChooseAll: (MergeChoice) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    var confirmsDiscard by remember { mutableStateOf(false) }
    val dismiss = {
        if (conflicts.indices.any { choices[it] != conflicts[it].initial }) confirmsDiscard = true else onDismiss()
    }
    Dialog(
        onDismissRequest = dismiss,
        // 選び終えるまでに何件も操作するので、外側に触れただけでは閉じない
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            dismissOnClickOutside = false
        )
    ) {
        Surface(Modifier.fillMaxSize().einkFocusFrame(), color = MaterialTheme.colorScheme.background) {
            Column(
                Modifier.fillMaxSize().safeDrawingPadding().padding(ZasSpace.s16),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                val width = Modifier.widthIn(max = 840.dp).fillMaxWidth()
                val listState = rememberLazyListState()
                val einkScrollConnection = rememberEinkNestedScrollConnection(listState)
                LazyColumn(
                    width.weight(1f).then(if (LocalEinkMode.current) Modifier.nestedScroll(einkScrollConnection) else Modifier),
                    state = listState
                ) {
                    item {
                        Column(
                            Modifier.padding(bottom = ZasSpace.s16),
                            verticalArrangement = Arrangement.spacedBy(ZasSpace.s8)
                        ) {
                            Text(
                                "競合の解消",
                                style = MaterialTheme.typography.titleLarge,
                                modifier = Modifier.semantics { heading() }
                            )
                            Text("端末とGitHubで食い違っている項目です。残す側を選んでください。ここに無い変更は自動で統合されます。")
                            closing?.let { Text(it) }
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(ZasSpace.s8),
                                verticalArrangement = Arrangement.spacedBy(ZasSpace.s8)
                            ) {
                                ZasOutlinedButton(onClick = { onChooseAll(MergeChoice.LOCAL) }) { Text("すべて端末にする") }
                                ZasOutlinedButton(onClick = { onChooseAll(MergeChoice.REMOTE) }) { Text("すべてGitHubにする") }
                            }
                        }
                    }
                    itemsIndexed(conflicts) { i, conflict ->
                        HorizontalDivider(color = ZasTheme.colors.border)
                        ConflictRow(conflict, choices[i]) { onChoose(i, it) }
                    }
                }
                HorizontalDivider(width, color = ZasTheme.colors.border)
                Row(
                    width.padding(top = ZasSpace.s8),
                    horizontalArrangement = Arrangement.spacedBy(ZasSpace.s8),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "未選択: ${choices.count { it == null }} / ${choices.size}",
                        Modifier.weight(1f),
                        color = ZasTheme.colors.textSecondary
                    )
                    ZasTextButton(onClick = dismiss) { Text("キャンセル") }
                    val resolved = choices.none { it == null }
                    if (discardsUnsaved) ZasDestructiveButton(onClick = onConfirm, enabled = resolved) { Text("破棄して統合する") }
                    else ZasButton(onClick = onConfirm, enabled = resolved) { Text("統合する") }
                }
            }
        }
    }
    if (confirmsDiscard) {
        DiscardChoicesDialog(onResume = { confirmsDiscard = false }, onDiscard = onDismiss)
    }
}

@Composable
private fun DiscardChoicesDialog(onResume: () -> Unit, onDiscard: () -> Unit) {
    AlertDialog(
        onDismissRequest = onResume,
        modifier = Modifier.einkFocusFrame(),
        title = { DialogTitle("統合をやめる") },
        text = { Text("競合の解消で選んだ内容は破棄されます。辞書は変更されません。") },
        confirmButton = { ZasDestructiveButton(onClick = onDiscard) { Text("破棄して閉じる") } },
        dismissButton = { ZasTextButton(onClick = onResume) { Text("選択を続ける") } }
    )
}

@Composable
private fun ConflictRow(conflict: MergeConflict, choice: MergeChoice?, onChoose: (MergeChoice) -> Unit) {
    val text = remember(conflict) { ConflictText(conflict) }
    Column(Modifier.padding(vertical = ZasSpace.s16), verticalArrangement = Arrangement.spacedBy(ZasSpace.s8)) {
        Row(horizontalArrangement = Arrangement.spacedBy(ZasSpace.s8), verticalAlignment = Alignment.CenterVertically) {
            Text(text.heading, Modifier.weight(1f, fill = false), fontWeight = FontWeight.Bold)
            ZasTag(text.kind)
        }
        Text(text.reason, color = ZasTheme.colors.textSecondary)
        Row(horizontalArrangement = Arrangement.spacedBy(ZasSpace.s16)) {
            Side("端末", text.local, Modifier.weight(1f))
            Side("GitHub", text.remote, Modifier.weight(1f))
        }
        RadioGroup(
            options = buildList<Pair<MergeChoice?, String>> {
                add(MergeChoice.LOCAL to "端末")
                add(MergeChoice.REMOTE to "GitHub")
                if (conflict.canKeepBoth) add(MergeChoice.BOTH to "両方残す")
            },
            selected = choice,
            onSelect = { it?.let(onChoose) },
            groupLabel = "「${text.heading}」で残す側"
        )
    }
}

@Composable
private fun Side(label: String, body: String, modifier: Modifier) {
    Column(modifier) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = ZasTheme.colors.textSecondary)
        SelectionContainer { Text(body, style = MaterialTheme.typography.bodyMedium) }
    }
}

/** 食い違い 1 件を、見比べて選べる文字にする。 */
internal class ConflictText(private val conflict: MergeConflict) {

    val heading: String =
        if (conflict.kind == MergeItemKind.SETTING) conflict.key
        else listOf(titleOf(conflict.local), titleOf(conflict.remote)).filter { it.isNotEmpty() }.distinct().joinToString(" / ")

    val kind: String = when (conflict.kind) {
        MergeItemKind.WORD -> "単語"
        MergeItemKind.EXAMPLE -> "例文"
        MergeItemKind.SETTING -> "辞書の設定"
    }

    val reason: String = when {
        conflict.isIdCollision ->
            "同じID（${conflict.id}）に別の項目があります。両方残すと、端末側のIDを振り直し、関連語と例文の参照も付け替えます。"
        conflict.kind == MergeItemKind.SETTING -> "両方で変更されています。"
        conflict.local == null -> "端末では削除され、GitHubでは変更されています。"
        // 初期値があるのは、基準が無く追加か削除か見分けられないとき（DictionaryMerge）
        conflict.remote == null && conflict.initial != null -> "GitHubにありません。端末での追加か、GitHubでの削除です。"
        conflict.remote == null -> "GitHubでは削除され、端末では変更されています。"
        else -> "両方で変更されています。"
    }

    val local: String = describe(conflict.local)
    val remote: String = describe(conflict.remote)

    private fun describe(item: Any?): String {
        if (item == null) return NONE
        if (conflict.kind == MergeItemKind.SETTING || item !is JSONObject) return limit(text(item))
        // 片側にしか無いときは見比べる項目が無いので、何が残る・消えるのかが分かる項目を出す
        val fields = conflict.fields.ifEmpty {
            if (conflict.kind == MergeItemKind.WORD) listOf("translations", "contents") else listOf("translation")
        }
        return fields.joinToString("\n") { "${label(it)}: ${limit(value(it, item.opt(it)))}" }
    }

    private fun label(field: String): String = when (field) {
        "entry" -> "見出し語"
        "translations", "translation" -> "訳語"
        "contents" -> "内容"
        "variations" -> "変化形"
        "relations" -> "関連語"
        "tags" -> "タグ"
        "sentence" -> "例文"
        "supplement" -> "補足"
        "offer" -> "出典"
        "words" -> if (conflict.kind == MergeItemKind.EXAMPLE) "単語" else field
        else -> field
    }

    private fun value(field: String, v: Any?): String {
        fun each(map: (JSONObject) -> String) = items(v).filterIsInstance<JSONObject>().map(map)
        return when (field) {
            "entry" -> text((v as? JSONObject)?.opt("form"))
            "translations" -> each { "［${text(it.opt("title"))}］${items(it.opt("forms")).joinToString(", ", transform = ::text)}" }.joinToString("\n")
            "contents" -> each { "${text(it.opt("title"))}: ${text(it.opt("text"))}" }.joinToString("\n")
            "variations" -> each { "${text(it.opt("title"))}: ${text(it.opt("form"))}" }.joinToString(", ")
            "relations" -> each { "${text(it.opt("title"))}: ${text(it.optJSONObject("entry")?.opt("form"))}" }.joinToString(", ")
            "tags" -> items(v).joinToString(", ", transform = ::text)
            "words" -> each { "id:${text(it.opt("id"))}" }.joinToString(", ")
            "offer" -> (v as? JSONObject)?.let { "${text(it.opt("catalog"))} ${text(it.opt("number"))}".trim() } ?: ""
            else -> text(v)
        }.ifEmpty { NONE }
    }

    private companion object {
        const val NONE = "（なし）"

        fun titleOf(item: Any?): String {
            val o = item as? JSONObject ?: return ""
            return text(o.optJSONObject("entry")?.opt("form")).ifEmpty { text(o.opt("sentence")) }.replace('\n', ' ')
        }

        fun items(v: Any?): List<Any?> = (v as? JSONArray)?.let { a -> List(a.length()) { a.opt(it) } } ?: emptyList()

        fun text(v: Any?): String = when (v) {
            null, JSONObject.NULL -> ""
            is JSONObject -> v.toString(2)
            is JSONArray -> v.toString(2)
            else -> v.toString()
        }

        /** 凡例のような長文で一覧が埋まらないようにする。 */
        fun limit(s: String): String = if (s.length <= 600) s else s.take(600) + "…"
    }
}
