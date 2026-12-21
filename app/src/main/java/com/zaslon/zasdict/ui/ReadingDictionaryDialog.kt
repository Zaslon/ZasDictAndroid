package com.zaslon.zasdict.ui

import com.zaslon.zasdict.ui.theme.ZasSpace
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.zaslon.zasdict.ui.theme.LocalEinkMode
import com.zaslon.zasdict.ui.theme.ZasTheme

/**
 * 辞書の読み込みが終わるまで、操作を止めて待たせる。
 * 画面の上に重ねるだけでは読み上げやキーボードで下の画面に届くため、別のウィンドウになるダイアログで覆う。
 * 戻る操作でも閉じない。端末内の読み込みだけに使い、通信を待つ処理には使わない（閉じられないまま待たせ続けるため）。
 */
@Composable
fun ReadingDictionaryDialog(active: Boolean) {
    if (!active) return
    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
    ) {
        val eink = LocalEinkMode.current
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            // 高コントラストモードは面と地が同じ白なので、枠で面を示す
            border = if (eink) BorderStroke(1.dp, ZasTheme.colors.border) else null,
        ) {
            Row(
                Modifier
                    .padding(ZasSpace.s24)
                    .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
                horizontalArrangement = Arrangement.spacedBy(ZasSpace.s16),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // 高コントラストモードではアニメーションを使わないため、回る印を出さず文だけで示す
                if (!eink) {
                    CircularProgressIndicator(
                        Modifier.size(24.dp),
                        color = ZasTheme.colors.accent,
                        strokeWidth = 3.dp,
                    )
                }
                Text("辞書を読み込んでいます。", style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}
