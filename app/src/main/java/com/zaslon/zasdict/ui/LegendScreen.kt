package com.zaslon.zasdict.ui

import com.zaslon.zasdict.ui.theme.ZasSpace
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.Divider
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.zaslon.zasdict.ui.theme.ZasTheme
import com.zaslon.zasdict.MainViewModel
import com.zaslon.zasdict.R
import com.zaslon.zasdict.Routes
import androidx.compose.ui.res.painterResource
import com.zaslon.zasdict.ui.theme.LocalEinkMode
import com.zaslon.zasdict.data.DictionaryStore
import com.zaslon.zasdict.domain.MarkdownParser
import org.json.JSONArray
import org.json.JSONObject

/**
 * 凡例画面（legend.py の LegendViewerWidget に相当）。
 * 辞書 JSON の legend（Markdown 文字列）と、現在の辞書の統計（品詞別語数・タグ別語数）を表示する。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LegendScreen(vm: MainViewModel, navController: NavController, snackbarHostState: SnackbarHostState) {

    val einkMode = LocalEinkMode.current

    // 音量キーでスクロール
    val scrollState = rememberScrollState()
    VolumeScrollEffect(scrollState)

    val einkScrollConnection = rememberEinkNestedScrollConnection(scrollState)

    // 辞書統計の集計
    val stats = remember(vm.wordCount, vm.hasUnsavedChanges) {
        val posCount = LinkedHashMap<String, Int>()
        val tagCount = LinkedHashMap<String, Int>()
        for (word in vm.store.wordList()) {
            for ((title, _) in DictionaryStore.translationsOf(word)) {
                if (title.isNotEmpty()) posCount[title] = (posCount[title] ?: 0) + 1
            }
            for (tag in DictionaryStore.tagsOf(word)) {
                tagCount[tag] = (tagCount[tag] ?: 0) + 1
            }
        }
        Pair(posCount, tagCount)
    }

    val legend = remember(vm.fileName, vm.wordCount, vm.hasUnsavedChanges) {
        MarkdownParser.parse(legendSource(vm.store.legend()))
    }

    Scaffold(
        snackbarHost = { AppSnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text("凡例") },
                navigationIcon = {
                    BackButton(onClick = { navController.popBackStack() })
                },
                actions = {
                    // 辞書を開いていないと書き戻す先が無いので編集させない。
                    if (vm.store.isLoaded) {
                        IconButton(onClick = { navController.navigate(Routes.LEGEND_EDITOR) }) {
                            Icon(painterResource(R.drawable.edit), contentDescription = "凡例を編集")
                        }
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .let { if (einkMode) it.nestedScroll(einkScrollConnection).verticalScroll(scrollState) else it.verticalScroll(scrollState) }
                .padding(ZasSpace.s16),
            verticalArrangement = Arrangement.spacedBy(ZasSpace.s16)
        ) {
            ZasCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(ZasSpace.s12)) {
                    if (legend.isEmpty()) {
                        Text(
                            "この辞書には凡例がありません。",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        SelectionContainer { MarkdownView(legend) }
                    }
                }
            }

            ZasCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(ZasSpace.s12), verticalArrangement = Arrangement.spacedBy(ZasSpace.of(6))) {
                    Text("辞書統計", style = MaterialTheme.typography.titleMedium, color = ZasTheme.colors.accent)
                    Text("総語数: ${vm.wordCount}", fontWeight = FontWeight.Medium)
                    if (stats.first.isNotEmpty()) {
                        Divider()
                        Text("品詞別", style = MaterialTheme.typography.labelMedium)
                        stats.first.entries.sortedByDescending { it.value }.forEach { (pos, count) ->
                            Text("$pos：$count", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    if (stats.second.isNotEmpty()) {
                        Divider()
                        Text("タグ別", style = MaterialTheme.typography.labelMedium)
                        stats.second.entries.sortedByDescending { it.value }.forEach { (tag, count) ->
                            Text("$tag：$count", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
    }
}

/**
 * legend を Markdown ソースにする。文字列でない legend は、構造を潰さずに読めるよう整形済み JSON を
 * コードブロックとして見せる（ZasDictWin も文字列以外は整形 JSON のまま表示する）。
 */
private fun legendSource(legend: Any?): String =
    if (legend == null || legend is String) legend as String? ?: "" else "```\n" + legendEditSource(legend) + "\n```"

/** 編集欄に出す中身。構造化 JSON は整形して JSON のまま編集させる（保存時に JSON として書き戻す）。 */
fun legendEditSource(legend: Any?): String = when (legend) {
    null -> ""
    is String -> legend
    is JSONObject -> legend.toString(2)
    is JSONArray -> legend.toString(2)
    else -> legend.toString()
}
