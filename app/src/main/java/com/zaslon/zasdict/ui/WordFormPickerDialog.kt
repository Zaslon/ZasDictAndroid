package com.zaslon.zasdict.ui

import com.zaslon.zasdict.ui.theme.ZasSpace
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Divider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import com.zaslon.zasdict.MainViewModel
import com.zaslon.zasdict.data.DictionaryStore
import com.zaslon.zasdict.domain.TranslationMatch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONObject
import com.zaslon.zasdict.ui.theme.einkFocusFrame

/**
 * 見出し語（前方一致）か訳語（部分一致）で検索して単語を選ぶ共通ダイアログ（関連語・関連単語選択などで共用）。
 *
 * 入力のたびに同期検索するとコンポーズ処理（UIスレッド）をブロックするため、
 * LaunchedEffect で入力を軽くデバウンスしたうえで Dispatchers.Default 上で検索する。
 * LaunchedEffect は key（query）が変わると前回のコルーチンを自動キャンセルするので、
 * 古い入力の検索結果が後から上書きしてしまうこともない。
 */
@Composable
fun WordFormPickerDialog(
    vm: MainViewModel,
    title: String,
    excludeIds: Set<Int> = emptySet(),
    onSelected: (Int, String) -> Unit,
    onDismiss: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    var candidates by remember { mutableStateOf<List<JSONObject>>(emptyList()) }

    LaunchedEffect(query, excludeIds) {
        if (query.isNotEmpty()) delay(80)
        val result = withContext(Dispatchers.Default) {
            vm.searchWordsForPicker(query).filter { DictionaryStore.idOf(it) !in excludeIds }
        }
        candidates = result
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.einkFocusFrame(),
        title = { DialogTitle(title) },
        text = {
            Column {
                OutlinedTextField(
                    colors = zasTextFieldColors(),
                    value = query,
                    onValueChange = { query = it },
                    label = { Text("見出し語か訳語で検索") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    textStyle = TextStyle(fontFamily = vm.headwordFontFamily)
                )
                Spacer(modifier = Modifier.height(ZasSpace.s8))
                LazyColumn(modifier = Modifier.heightIn(max = 320.dp)) {
                    items(candidates) { word ->
                        val id = DictionaryStore.idOf(word)
                        val form = DictionaryStore.formOf(word)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelected(id, form) }
                                .padding(vertical = ZasSpace.s8, horizontal = ZasSpace.s4)
                        ) {
                            Text(form, fontFamily = vm.headwordFontFamily)
                            val tr = DictionaryStore.translationsOf(word).let { all ->
                                // 2 行目以降の訳語で当たったときも、選ばれた理由が見えるようにする
                                all.minByOrNull { TranslationMatch.rank(it.second, query) ?: Int.MAX_VALUE }
                            }
                            if (tr != null) {
                                Text(
                                    "${tr.first}：${tr.second.joinToString(", ")}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                        }
                        Divider()
                    }
                }
            }
        },
        confirmButton = {
            ZasTextButton(onClick = onDismiss) { Text("キャンセル") }
        }
    )
}
