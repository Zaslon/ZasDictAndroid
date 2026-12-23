package com.zaslon.zasdict.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.zaslon.zasdict.ui.theme.ZasTheme
import com.zaslon.zasdict.MainViewModel
import com.zaslon.zasdict.R
import com.zaslon.zasdict.Routes
import com.zaslon.zasdict.data.DictionaryStore
import com.zaslon.zasdict.domain.Const
import com.zaslon.zasdict.domain.Etymology
import com.zaslon.zasdict.ui.theme.ZasSpace
import com.zaslon.zasdict.ui.theme.LocalEinkMode

/**
 * 単語詳細画面（デスクトップ版の詳細ペイン＋detail.css に相当）。
 * モバイルでは分割表示ではなく独立した画面として遷移する。
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DetailScreen(
    vm: MainViewModel,
    navController: NavController,
    wordId: Int,
    snackbarHostState: SnackbarHostState,
    isPane: Boolean = false,
    onSelectWord: ((Int?) -> Unit)? = null
) {
    val word = vm.wordById(wordId)

    val einkMode = LocalEinkMode.current

    // 音量キーで詳細をスクロール
    val scrollState = rememberScrollState()
    VolumeScrollEffect(scrollState)

    val einkScrollConnection = rememberEinkNestedScrollConnection(scrollState)

    Scaffold(
        snackbarHost = { if (!isPane) AppSnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text("詳細") },
                navigationIcon = {
                    if (!isPane) {
                        BackButton(onClick = { navController.popBackStack() })
                    }
                },
                actions = {
                    // 関連語をたどって詳細が何枚も積み重なっても、一度で検索画面へ戻れるようにする。
                    // 横長の 2 列表示では検索画面が隣に見えているので出さない。
                    if (!isPane) {
                        IconButton(onClick = {
                            navController.popBackStack(Routes.SEARCH, inclusive = false)
                        }) {
                            Icon(painterResource(R.drawable.home), contentDescription = "ホーム")
                        }
                    }
                    IconButton(onClick = { vm.undoEdit() }, enabled = vm.canUndoEditOf(wordId)) {
                        Icon(painterResource(R.drawable.undo), contentDescription = "単語の登録を元に戻す")
                    }
                    IconButton(onClick = { vm.redoEdit() }, enabled = vm.canRedoEditOf(wordId)) {
                        Icon(painterResource(R.drawable.redo), contentDescription = "単語の登録をやり直す")
                    }
                    IconButton(onClick = {
                        vm.startEditEntry(wordId)
                        if (vm.editorDraft != null) navController.navigate(Routes.EDITOR)
                    }) { Icon(painterResource(R.drawable.edit), contentDescription = "単語を編集") }
                    IconButton(onClick = {
                        vm.startDuplicateEntry(wordId)
                        if (vm.editorDraft != null) navController.navigate(Routes.EDITOR)
                    }) { Icon(painterResource(R.drawable.content_copy), contentDescription = "単語を複製") }
                    IconButton(onClick = {
                        vm.deleteWord(wordId)
                        if (isPane) onSelectWord?.invoke(null)
                        else navController.popBackStack()
                    }) {
                        Icon(painterResource(R.drawable.delete), contentDescription = "単語を削除")
                    }
                }
            )
        }
    ) { padding ->
        if (word == null) {
            Column(modifier = Modifier.padding(padding).padding(ZasSpace.s16)) {
                Text("この単語は存在しません（削除された可能性があります）。")
            }
            return@Scaffold
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .let { if (einkMode) it.nestedScroll(einkScrollConnection).verticalScroll(scrollState) else it.verticalScroll(scrollState) }
                .padding(ZasSpace.s16),
            verticalArrangement = Arrangement.spacedBy(ZasSpace.s12)
        ) {
            // 他所へ貼り付けられるよう、文字の部分は選んでコピーできるようにする（rules.md「表示した情報はコピーできるようにする」）。
            // 関連語と参照例文は押すと移動する要素で、選択と押下がぶつかるため含めない。
            SelectionContainer {
                Column(verticalArrangement = Arrangement.spacedBy(ZasSpace.s12)) {
                    // --- form ---
                    Text(
                        text = DictionaryStore.formOf(word),
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        fontFamily = vm.headwordFontFamily
                    )

                    // --- 発音記号 ---
                    DictionaryStore.pronunciationOf(word)?.let { pron ->
                        Text(
                            text = "/$pron/",
                            style = MaterialTheme.typography.bodyLarge,
                            fontStyle = FontStyle.Italic,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    // --- translations ---
                    val translations = DictionaryStore.translationsOf(word)
                    if (translations.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(ZasSpace.s4)) {
                            translations.forEachIndexed { i, (title, forms) ->
                                Text(
                                    text = "${i + 1}. $title：${forms.joinToString(", ")}",
                                    style = MaterialTheme.typography.bodyLarge
                                )
                            }
                        }
                    }

                    // --- contents（発音記号以外） ---
                    val contents = DictionaryStore.contentsOf(word)
                        .filter { it.first != Const.PRONUNCIATION_TITLE }
                    contents.forEach { (title, text) ->
                        Column {
                            Text(
                                text = title,
                                style = MaterialTheme.typography.titleSmall,
                                color = ZasTheme.colors.accent
                            )
                            Text(
                                text = if (title == Const.ETYMOLOGY_TITLE) etymologyText(text, vm.headwordFontFamily) else AnnotatedString(text),
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }

                    // --- variations ---
                    val variations = DictionaryStore.variationsOf(word)
                    if (variations.isNotEmpty()) {
                        Column {
                            Text(
                                text = "変化形",
                                style = MaterialTheme.typography.titleSmall,
                                color = ZasTheme.colors.accent
                            )
                            variations.forEach { (title, form) ->
                                Text(
                                    text = "$title：$form",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontFamily = vm.headwordFontFamily
                                )
                            }
                        }
                    }
                }
            }

            // --- relations（title ごとにまとめ、タップで該当語へ遷移） ---
            val relations = DictionaryStore.relationsOf(word)
            if (relations.isNotEmpty()) {
                val grouped = LinkedHashMap<String, MutableList<Pair<Int, String>>>()
                for ((title, tid, tform) in relations) {
                    grouped.getOrPut(title) { mutableListOf() }.add(Pair(tid, tform))
                }
                grouped.forEach { (title, targets) ->
                    Column {
                        Text(
                            text = "【$title】",
                            style = MaterialTheme.typography.titleSmall,
                            color = ZasTheme.colors.accent
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(ZasSpace.of(6))) {
                            targets.forEach { (tid, tform) ->
                                SuggestionChip(
                                    onClick = {
                                        if (vm.wordById(tid) != null) {
                                            if (isPane) onSelectWord?.invoke(tid)
                                            else navController.navigate(Routes.detail(tid))
                                        }
                                    },
                                    label = {
                                        Text(tform, fontFamily = vm.headwordFontFamily)
                                    }
                                )
                            }
                        }
                    }
                }
            }

            // --- tags ---
            val tags = DictionaryStore.tagsOf(word)
            if (tags.isNotEmpty()) {
                SelectionContainer {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(ZasSpace.of(6))) {
                        tags.forEach { tag ->
                            ZasTag(tag)
                        }
                    }
                }
            }

            // --- 参照例文 ---
            val examples = remember(vm.examplesVersion, wordId) { vm.examplesByWordId(wordId) }
            if (examples.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(ZasSpace.s8)) {
                    Text(
                        text = "参照例文",
                        style = MaterialTheme.typography.titleSmall,
                        color = ZasTheme.colors.accent
                    )
                    examples.forEach { ex ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    val exId = ex.optInt("id", -1)
                                    if (exId >= 0) {
                                        vm.startEditExample(exId)
                                        navController.navigate(Routes.EXAMPLE_EDITOR)
                                    }
                                }
                                .padding(vertical = ZasSpace.s4),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = ex.optString("sentence", ""),
                                style = MaterialTheme.typography.bodyMedium,
                                fontFamily = vm.headwordFontFamily
                            )
                            val exTranslation = ex.optString("translation", "")
                            if (exTranslation.isNotEmpty()) {
                                Text(
                                    text = exTranslation,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(48.dp))
        }
    }

}

/** 語源欄の、イジェール語と判定した部分だけを Heksa で描く。Heksa を使わない設定では文字列そのまま。 */
private fun etymologyText(text: String, heksa: FontFamily?): AnnotatedString {
    if (heksa == null) return AnnotatedString(text)
    return buildAnnotatedString {
        for (seg in Etymology.split(text)) {
            if (seg.isIdyerin) withStyle(SpanStyle(fontFamily = heksa)) { append(seg.text) }
            else append(seg.text)
        }
    }
}
