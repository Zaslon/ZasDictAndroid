package com.zaslon.zasdict.ui

import com.zaslon.zasdict.ui.theme.ZasSpace
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.zaslon.zasdict.MainViewModel
import com.zaslon.zasdict.ui.theme.LocalEinkMode
import com.zaslon.zasdict.ui.theme.ZasTheme

/** 凡例（辞書 JSON の legend）の編集画面。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LegendEditorScreen(vm: MainViewModel, navController: NavController, snackbarHostState: SnackbarHostState) {

    val einkMode = LocalEinkMode.current

    val scrollState = rememberScrollState()
    VolumeScrollEffect(scrollState)
    val einkScrollConnection = rememberEinkNestedScrollConnection(scrollState)

    val legend = remember { vm.store.legend() }
    val isMarkdown = legend == null || legend is String
    val initial = remember { legendEditSource(legend) }
    var draft by rememberSaveable { mutableStateOf(initial) }
    var error by remember { mutableStateOf<String?>(null) }

    Scaffold(
        snackbarHost = { AppSnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text("凡例を編集") },
                navigationIcon = {
                    EditorCloseButton(hasChanges = draft != initial, subject = "凡例", commitLabel = "適用") {
                        navController.popBackStack()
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
            OutlinedTextField(
                colors = zasTextFieldColors(),
                value = draft,
                onValueChange = { draft = it; error = null },
                label = { Text(if (isMarkdown) "凡例（Markdown）" else "凡例（JSON）") },
                supportingText = {
                    Text(
                        if (isMarkdown) "見出し・リスト・表・強調・リンクなどの Markdown が使えます"
                        else "この辞書の凡例は JSON で書かれているため、JSON のまま編集します"
                    )
                },
                isError = error != null,
                minLines = 12,
                modifier = Modifier.fillMaxWidth()
            )

            error?.let { Text(it, color = ZasTheme.colors.errorText) }

            ZasButton(
                onClick = {
                    if (draft == initial) {
                        navController.popBackStack()
                        return@ZasButton
                    }
                    error = vm.updateLegend(draft)
                    if (error == null) navController.popBackStack()
                },
                enabled = vm.store.isLoaded
            ) {
                Text("適用")
            }
        }
    }
}
