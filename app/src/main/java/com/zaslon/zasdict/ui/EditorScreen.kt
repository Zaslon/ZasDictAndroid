package com.zaslon.zasdict.ui

import com.zaslon.zasdict.ui.theme.ZasSpace
import androidx.compose.ui.res.painterResource
import com.zaslon.zasdict.R
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.navigation.NavController
import com.zaslon.zasdict.ui.theme.ZasTheme
import com.zaslon.zasdict.DraftContent
import com.zaslon.zasdict.DraftRelation
import com.zaslon.zasdict.DraftVariation
import com.zaslon.zasdict.EditorDraft
import com.zaslon.zasdict.MainViewModel
import com.zaslon.zasdict.domain.Const
import com.zaslon.zasdict.domain.SpecialPron
import com.zaslon.zasdict.domain.TagChoice
import com.zaslon.zasdict.ui.theme.LocalEinkMode
import com.zaslon.zasdict.ui.theme.einkFocusFrame

/**
 * 単語編集画面（editor.py の EntryEditorDialog に相当）。
 * 新規登録・編集・複製を1画面で扱う。
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun EditorScreen(
    vm: MainViewModel,
    navController: NavController,
    snackbarHostState: SnackbarHostState
) {
    // 画面表示時のドラフトを一度だけ取得する。
    // commitDraft() / discardDraft() で vm.editorDraft が null になっても、
    // 再コンポーズ時にここで popBackStack が再実行されないようにする
    // （二重popで検索画面まで消えて白画面になるのを防ぐ）。
    val draft = remember { vm.editorDraft }
    if (draft == null) {
        // ドラフトがない状態で開かれた場合のみ、一度だけ戻る
        LaunchedEffect(Unit) { navController.popBackStack() }
        return
    }

    var form by remember { mutableStateOf(draft.form) }
    var pronunciation by remember { mutableStateOf(draft.pronunciation) }
    val translations = remember { draft.translations.toMutableStateList() }
    val vocabulary = vm.vocabulary
    val contents = remember {
        // 設定の内容欄の種類の順、続けてその他の既存タイトルの順で初期表示する
        draft.contents.sortedBy { vocabulary.contentRank(it.title) }.toMutableStateList()
    }
    val relations = remember { draft.relations.toMutableStateList() }
    var tags by remember { mutableStateOf(draft.tags) }
    val variations = remember { draft.variations.toMutableStateList() }

    var showRelationPicker by remember { mutableStateOf<Int?>(null) } // 編集対象 relation index

    val choices = remember { vm.editChoices() }
    val posTitles = remember { vm.posTitles() }

    val einkMode = LocalEinkMode.current

    // 音量キーで編集画面をスクロール
    val scrollState = rememberScrollState()
    VolumeScrollEffect(scrollState)

    val einkScrollConnection = rememberEinkNestedScrollConnection(scrollState)

    val isNew = draft.originalId == null

    fun buildDraft() = EditorDraft(
        originalId = draft.originalId,
        form = form,
        pronunciation = pronunciation,
        translations = translations.toList(),
        contents = contents.toList(),
        relations = relations.toList(),
        tags = tags,
        variations = variations.toList()
    )

    // ドラフトそのものではなく、画面を開いた時点の状態と比べる。
    // 内容欄は開くときに並べ替えるため、ドラフトと比べると無編集でも差が出る。
    // 退避から戻した場合は、戻した内容がすでに編集済みなので、退避しておいた開いた時点の状態と比べる。
    val initialDraft = remember { vm.editorDraftBaseline ?: buildDraft() }

    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        vm.stashEditorDraft(initialDraft, buildDraft())
    }

    // 保存を押すまでは空欄を咎めない。開いた直後から赤くすると、まだ入力していないだけなのに失敗に見える。
    var showFormError by remember { mutableStateOf(false) }
    var showPosError by remember { mutableStateOf(false) }

    Scaffold(
        snackbarHost = { AppSnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(if (isNew) "単語を追加" else "単語を編集") },
                navigationIcon = {
                    EditorCloseButton(
                        hasChanges = buildDraft() != initialDraft,
                        subject = form.trim()
                    ) {
                        vm.discardDraft()
                        navController.popBackStack()
                    }
                },
                actions = {
                    IconButton(onClick = {
                        showPosError = true
                        if (form.isBlank()) {
                            showFormError = true
                        } else if (vm.commitDraft(buildDraft())) {
                            navController.popBackStack()
                        }
                    }) { Icon(painterResource(R.drawable.check), contentDescription = "登録") }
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
            verticalArrangement = Arrangement.spacedBy(ZasSpace.s12)
        ) {
            // 見出し語
            // 補足文は常に出しておき、エラーの文と入れ替える（出し入れすると下の欄の位置が動く）
            val formMissing = showFormError && form.isBlank()
            OutlinedTextField(
                colors = zasTextFieldColors(),
                value = form,
                onValueChange = { form = it },
                label = { Text("見出し語") },
                singleLine = true,
                isError = formMissing,
                supportingText = { Text(if (formMissing) "見出し語を入力してください" else "必須") },
                modifier = Modifier.fillMaxWidth(),
                textStyle = TextStyle(fontFamily = vm.headwordFontFamily)
            )

            // 発音記号
            OutlinedTextField(
                colors = zasTextFieldColors(),
                value = pronunciation,
                onValueChange = { pronunciation = it },
                label = { Text("発音記号") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            // ----------------------------------------------------------
            SectionHeader("訳語")
            translations.forEachIndexed { index, t ->
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(ZasSpace.s4)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(ZasSpace.s8)
                    ) {
                        PosDropdown(
                            value = t.title,
                            options = posTitles,
                            isError = showPosError && t.lacksPos(posTitles),
                            onValueChange = { translations[index] = t.copy(title = it) },
                            modifier = Modifier.width(140.dp)
                        )
                        // タグの一覧が無い辞書では付ける入口を出さない（既に付いているタグは下に出す）
                        if (choices.translationTags.isNotEmpty()) {
                            TagAddDropdown(
                                options = choices.translationTags.filter { it.name !in t.tags },
                                onPick = { translations[index] = t.copy(tags = t.tags + it.name) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    if (t.tags.isNotEmpty()) {
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(ZasSpace.of(6)),
                            verticalArrangement = Arrangement.spacedBy(ZasSpace.s4)
                        ) {
                            t.tags.forEach { tag ->
                                InputChip(
                                    selected = false,
                                    onClick = {},
                                    label = { Text(tag) },
                                    trailingIcon = {
                                        Icon(
                                            painterResource(R.drawable.close),
                                            contentDescription = "タグ「${tag}」を外す",
                                            modifier = Modifier.clickable { translations[index] = t.copy(tags = t.tags - tag) }
                                        )
                                    }
                                )
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(ZasSpace.s8)
                    ) {
                        OutlinedTextField(
                            colors = zasTextFieldColors(),
                            value = t.forms,
                            onValueChange = { translations[index] = t.copy(forms = it) },
                            label = { Text("訳語（,区切り）") },
                            modifier = Modifier.weight(1f),
                            singleLine = true
                        )
                        IconButton(onClick = { translations.removeAt(index) }) {
                            Icon(painterResource(R.drawable.delete), contentDescription = "訳語を削除")
                        }
                    }
                }
            }
            ZasOutlinedButton(onClick = { translations.add(vm.newTranslation()) }) {
                Icon(painterResource(R.drawable.add), contentDescription = null)
                Text("訳語を追加")
            }

            // ----------------------------------------------------------
            SectionHeader("内容")

            contents.forEachIndexed { index, c ->
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(ZasSpace.s8)
                    ) {
                        Text(
                            text = c.title.ifEmpty { "（無題）" },
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { contents.removeAt(index) }) {
                            Icon(painterResource(R.drawable.delete), contentDescription = "${c.title.ifEmpty { "内容" }}を削除")
                        }
                    }
                    OutlinedTextField(
                        colors = zasTextFieldColors(),
                        value = c.text,
                        onValueChange = { contents[index] = c.copy(text = it) },
                        label = { Text("本文") },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 2
                    )
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(ZasSpace.s4)) {
                vocabulary.contentTypes.forEach { title ->
                    val exists = contents.any { it.title == title }
                    // 追加済みのものは隠さず無効にする（隠すと下のボタンの位置がずれる）
                    ZasOutlinedButton(
                        enabled = !exists,
                        onClick = {
                            contents.add(DraftContent(title = title))
                            val sorted = contents.sortedBy { vocabulary.contentRank(it.title) }
                            contents.clear()
                            contents.addAll(sorted)
                        }
                    ) {
                        Icon(painterResource(R.drawable.add), contentDescription = null)
                        Text("${title}を追加")
                    }
                }
            }

            // ----------------------------------------------------------
            SectionHeader("関連語（対照関係は相手側にも自動登録されます）")
            relations.forEachIndexed { index, r ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(ZasSpace.s8)
                ) {
                    RelationDropdown(
                        value = r.title,
                        options = vocabulary.relationTitles,
                        onValueChange = { relations[index] = r.copy(title = it) },
                        modifier = Modifier.width(130.dp)
                    )
                    // 入力欄は自分でタップを受けてしまうため enabled = false で外側の clickable に渡す。
                    // 無効の色のままだと押せない欄に見えるので、色だけ有効時のものに戻す。
                    OutlinedTextField(
                        value = r.targetForm.ifEmpty { "（未選択）" },
                        onValueChange = { },
                        readOnly = true,
                        label = { Text("関連語") },
                        modifier = Modifier
                            .weight(1f)
                            .clickable { showRelationPicker = index },
                        enabled = false,
                        colors = zasTextFieldColors().copy(
                            disabledTextColor = MaterialTheme.colorScheme.onSurface,
                            disabledIndicatorColor = ZasTheme.colors.inputBorder,
                            disabledLabelColor = ZasTheme.colors.textSecondary,
                            disabledContainerColor = ZasTheme.colors.inputBackground
                        ),
                        textStyle = TextStyle(fontFamily = vm.headwordFontFamily)
                    )
                    ZasTextButton(onClick = { showRelationPicker = index }) { Text("選択") }
                    IconButton(onClick = { relations.removeAt(index) }) {
                        Icon(painterResource(R.drawable.delete), contentDescription = "関連語を削除")
                    }
                }
            }
            ZasOutlinedButton(onClick = {
                // 設定で「関連」を外していれば、一覧の先頭の関係で始める
                val titles = vocabulary.relationTitles
                relations.add(DraftRelation(title = if ("関連" in titles) "関連" else titles.first()))
            }) {
                Icon(painterResource(R.drawable.add), contentDescription = null)
                Text("関連語を追加")
            }

            // ----------------------------------------------------------
            SectionHeader("変化形")
            variations.forEachIndexed { index, v ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(ZasSpace.s8)
                ) {
                    OutlinedTextField(
                        colors = zasTextFieldColors(),
                        value = v.title,
                        onValueChange = { variations[index] = v.copy(title = it) },
                        label = { Text("名称") },
                        modifier = Modifier.width(140.dp),
                        singleLine = true
                    )
                    OutlinedTextField(
                        colors = zasTextFieldColors(),
                        value = v.form,
                        onValueChange = { variations[index] = v.copy(form = it) },
                        label = { Text("形") },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        textStyle = TextStyle(fontFamily = vm.headwordFontFamily)
                    )
                    IconButton(onClick = { variations.removeAt(index) }) {
                        Icon(painterResource(R.drawable.delete), contentDescription = "変化形を削除")
                    }
                }
            }
            ZasOutlinedButton(onClick = { variations.add(DraftVariation()) }) {
                Icon(painterResource(R.drawable.add), contentDescription = null)
                Text("変化形を追加")
            }

            // ----------------------------------------------------------
            SectionHeader("タグ")
            OutlinedTextField(
                colors = zasTextFieldColors(),
                value = tags,
                onValueChange = { tags = it },
                label = { Text("タグ（,区切り）") },
                supportingText = { Text("「${SpecialPron.TAG}」は発音記号の有無に合わせて登録時に付け外しします") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )

            Spacer(modifier = Modifier.height(ZasSpace.s64))
        }
    }

    // 関係先の単語選択ダイアログ
    showRelationPicker?.let { index ->
        WordFormPickerDialog(
            vm = vm,
            title = "関連語を選ぶ",
            onSelected = { id, formStr ->
                relations[index] = relations[index].copy(targetId = id, targetForm = formStr)
                showRelationPicker = null
            },
            onDismiss = { showRelationPicker = null }
        )
    }
}

@Composable
private fun SectionHeader(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        color = ZasTheme.colors.accent,
        modifier = Modifier.semantics { heading() }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PosDropdown(
    value: String,
    options: List<String>,
    isError: Boolean,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }, modifier = modifier) {
        OutlinedTextField(
            colors = zasTextFieldColors(),
            value = value,
            onValueChange = { },
            readOnly = true,
            label = { Text("品詞") },
            isError = isError,
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier = Modifier.menuAnchor()
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }, modifier = Modifier.einkFocusFrame()) {
            options.forEach { pos ->
                DropdownMenuItem(
                    text = { Text(pos) },
                    onClick = { onValueChange(pos); expanded = false }
                )
            }
        }
    }
}

/** 選ぶとタグを付けて欄を空に戻すので、この欄はいつも「付ける」入口のまま。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TagAddDropdown(options: List<TagChoice>, onPick: (TagChoice) -> Unit, modifier: Modifier = Modifier) {
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = it && options.isNotEmpty() },
        modifier = modifier
    ) {
        OutlinedTextField(
            colors = zasTextFieldColors(),
            value = "",
            onValueChange = { },
            readOnly = true,
            enabled = options.isNotEmpty(),
            label = { Text("タグを付ける") },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier = Modifier.menuAnchor()
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }, modifier = Modifier.einkFocusFrame()) {
            options.forEach { tag ->
                DropdownMenuItem(
                    text = { Text(tag.label) },
                    onClick = { onPick(tag); expanded = false }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RelationDropdown(value: String, options: List<String>, onValueChange: (String) -> Unit, modifier: Modifier = Modifier) {
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }, modifier = modifier) {
        OutlinedTextField(
            colors = zasTextFieldColors(),
            value = value,
            onValueChange = { },
            readOnly = true,
            label = { Text("関係") },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier = Modifier.menuAnchor()
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }, modifier = Modifier.einkFocusFrame()) {
            options.forEach { rel ->
                DropdownMenuItem(
                    text = { Text(rel) },
                    onClick = { onValueChange(rel); expanded = false }
                )
            }
        }
    }
}

