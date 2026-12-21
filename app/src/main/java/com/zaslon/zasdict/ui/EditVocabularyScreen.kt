package com.zaslon.zasdict.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.navigation.NavController
import com.zaslon.zasdict.MainViewModel
import com.zaslon.zasdict.domain.Const
import com.zaslon.zasdict.domain.EditVocabulary
import com.zaslon.zasdict.ui.theme.LocalEinkMode
import com.zaslon.zasdict.ui.theme.ZasSpace

/**
 * 関係と内容欄の種類の編集画面。辞書ではなく端末に保存する。
 * 設定画面の他の項目は選んだ時点で反映するが、ここは複数行の文を書き終えてから読むため［適用］で反映する。
 * 反映方式が違うので、設定画面の中に置かず別の画面にする（ZasDesignSystem rules.md「設定の反映方式を混在させない」）。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditVocabularyScreen(vm: MainViewModel, navController: NavController, snackbarHostState: SnackbarHostState) {
    val einkMode = LocalEinkMode.current
    val scrollState = rememberScrollState()
    VolumeScrollEffect(scrollState)
    val einkScrollConnection = rememberEinkNestedScrollConnection(scrollState)

    val initial = remember { vm.vocabulary }
    var relationText by remember { mutableStateOf(initial.relationText) }
    var contentTypeText by remember { mutableStateOf(initial.contentTypeText) }

    Scaffold(
        snackbarHost = { AppSnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text("関係と内容欄") },
                navigationIcon = {
                    EditorCloseButton(
                        hasChanges = relationText != initial.relationText || contentTypeText != initial.contentTypeText,
                        subject = "関係と内容欄",
                        commitLabel = "適用"
                    ) { navController.popBackStack() }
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
            OutlinedTextField(
                colors = zasTextFieldColors(),
                value = relationText,
                onValueChange = { relationText = it },
                label = { Text("関係の対照表（1行に「関係=相手側」）") },
                supportingText = { Text("片側に関連語を登録すると、相手側には「=」の右の関係で登録する。例: 上位語=下位語") },
                minLines = 6,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                colors = zasTextFieldColors(),
                value = contentTypeText,
                onValueChange = { contentTypeText = it },
                label = { Text("内容欄の種類（1行に1つ）") },
                supportingText = { Text("編集画面に、書いた順で追加ボタンを並べる。${Const.PRONUNCIATION_TITLE}は専用の欄があるため書かない") },
                minLines = 4,
                modifier = Modifier.fillMaxWidth()
            )

            Row(horizontalArrangement = Arrangement.spacedBy(ZasSpace.s8)) {
                // 入力欄だけを既定値で書き直す。保存は［適用］まで行わない。
                ZasOutlinedButton(onClick = {
                    relationText = EditVocabulary.DEFAULT.relationText
                    contentTypeText = EditVocabulary.DEFAULT.contentTypeText
                }) { Text("既定に戻す") }
                ZasButton(onClick = {
                    if (vm.updateVocabulary(relationText, contentTypeText)) navController.popBackStack()
                }) { Text("適用") }
            }
        }
    }
}
