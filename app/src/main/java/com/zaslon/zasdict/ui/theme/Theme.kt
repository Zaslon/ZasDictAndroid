package com.zaslon.zasdict.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

// 値は ZasDesignSystem の design-system/tokens.md から写す。tokens.md は生成物なので、
// 値を変えるときは ZasDesignSystem 側を直して書き出し直し、ここへ写し直す。

/** E-inkモード（デザインシステムの高コントラストモード）が有効かどうかを各画面へ伝える */
val LocalEinkMode = staticCompositionLocalOf { false }

/** 密度が「詰める」かどうか。余白（[ZasSpace]）と文字スタイルの行高を詰める。 */
val LocalCompactDensity = staticCompositionLocalOf { false }

/**
 * 余白のトークン（tokens.md「余白」）。「詰める」では半分にする。
 * 4 未満の値は枠線を重ねる等の継ぎ目の調整で、変えると線がずれるため [of] でも変えない。
 * 操作要素の最小の大きさ（48dp 等）は密度で変えないので、ここを通さず dp で書く。
 */
object ZasSpace {
    val s4: Dp @Composable @ReadOnlyComposable get() = of(4)
    val s8: Dp @Composable @ReadOnlyComposable get() = of(8)
    val s12: Dp @Composable @ReadOnlyComposable get() = of(12)
    val s16: Dp @Composable @ReadOnlyComposable get() = of(16)
    val s24: Dp @Composable @ReadOnlyComposable get() = of(24)
    val s32: Dp @Composable @ReadOnlyComposable get() = of(32)
    val s64: Dp @Composable @ReadOnlyComposable get() = of(64)

    @Composable
    @ReadOnlyComposable
    fun of(value: Int): Dp = if (LocalCompactDensity.current && value >= 4) (value / 2f).dp else value.dp
}

/** アプリの配色の選び方。ライト・ダークを端末の設定と別に切り替えられるようにする。 */
enum class ThemeMode { SYSTEM, LIGHT, DARK }

/** Material の ColorScheme に割り当てられないトークン */
@Immutable
data class ZasColors(
    val textSecondary: Color,
    val border: Color,
    val divider: Color,
    val accent: Color,
    val buttonText: Color,
    val buttonBorder: Color,
    val inputBackground: Color,
    val inputBorder: Color,
    val disabled: Color,
    val onDisabled: Color,
    val disabledText: Color,
    val destructive: Color,
    val onDestructive: Color,
    val errorText: Color,
    val selectedBackground: Color,
    /** 選択中の背景の上の文字。高コントラストモードでは背景を図の色で塗るため、文字を地の色に替える。 */
    val onSelectedBackground: Color,
    val inverseBackground: Color,
    val inverseText: Color,
    val inverseAction: Color,
    val statusbarText: Color,
    val statusbarHighlight: Color,
    val statusbarSuccess: Color,
    val statusbarWarning: Color,
    val statusbarError: Color,
    val notificationInfo: Color,
    val notificationSuccess: Color,
    val notificationWarning: Color,
    val notificationError: Color,
)

private object Palette {
    val white = Color(0xFFFFFFFF)
    val black = Color(0xFF000000)
    val gray50 = Color(0xFFF2F2F2)
    val gray200 = Color(0xFFCCCCCC)
    val gray300 = Color(0xFFB3B3B3)
    val gray500 = Color(0xFF7F7F7F)
    val gray536 = Color(0xFF767676)
    val gray600 = Color(0xFF666666)
    val gray700 = Color(0xFF4D4D4D)
    val gray900 = Color(0xFF1A1A1A)
    val key100 = Color(0xFFD8E3FF)
    val key300 = Color(0xFF9AB6FF)
    val key600 = Color(0xFF4061DB)
    val key700 = Color(0xFF2E49C1)
    val key900 = Color(0xFF1C2EA6)
    val key1000 = Color(0xFF141D94)
    val red100 = Color(0xFFFFDADA)
    val red300 = Color(0xFFFF9696)
    val red800 = Color(0xFFEC0000)
    val red900 = Color(0xFFCE0000)
    val red1100 = Color(0xFF850000)
    val green100 = Color(0xFFC2E5D1)
    val green300 = Color(0xFF71C598)
    val green900 = Color(0xFF115A36)
    val green1100 = Color(0xFF08351F)
    val yellow100 = Color(0xFFFFF0B3)
    val yellow300 = Color(0xFFFFD43D)
    val yellow1000 = Color(0xFF806300)
    val yellow1200 = Color(0xFF604B00)
    val cyan100 = Color(0xFFC8F8FF)
    val cyan300 = Color(0xFF79E2F2)
    val cyan900 = Color(0xFF006F83)
    val cyan1100 = Color(0xFF004C59)
    val bgLight0 = white
    val bgLight1 = gray50
    val bgDark0 = Color(0xFF181818)
    val bgDark1 = Color(0xFF212121)
    val bgDark2 = Color(0xFF2A2A2A)
    val bgDark3 = Color(0xFF333333)
}

// Material の色付きの面（トーンエレベーション）は、トークンに無い色を作るので使わない。
// surfaceTint を透明にして無効にする。
// surfaceContainerLow は段階 2（ドロワー・メニュー）、surfaceContainerHigh は段階 3（AlertDialog）に当たる。
private val LightColors = with(Palette) {
    lightColorScheme(
        primary = key900, onPrimary = white,
        primaryContainer = key100, onPrimaryContainer = black,
        secondary = key900, onSecondary = white,
        secondaryContainer = key100, onSecondaryContainer = black,
        tertiary = key700, onTertiary = white,
        tertiaryContainer = key100, onTertiaryContainer = black,
        background = bgLight0, onBackground = black,
        surface = bgLight1, onSurface = black,
        surfaceVariant = bgLight1, onSurfaceVariant = gray600,
        surfaceTint = Color.Transparent,
        surfaceContainerLowest = bgLight0,
        surfaceContainerLow = bgLight1,
        surfaceContainer = bgLight1,
        surfaceContainerHigh = bgLight1,
        surfaceContainerHighest = bgLight1,
        inverseSurface = gray900, inverseOnSurface = white, inversePrimary = key300,
        error = red900, onError = white,
        errorContainer = red100, onErrorContainer = black,
        outline = gray500, outlineVariant = gray200,
        scrim = black
    )
}

private val DarkColors = with(Palette) {
    darkColorScheme(
        primary = key600, onPrimary = white,
        primaryContainer = key1000, onPrimaryContainer = white,
        secondary = key600, onSecondary = white,
        secondaryContainer = key1000, onSecondaryContainer = white,
        tertiary = key300, onTertiary = black,
        tertiaryContainer = key1000, onTertiaryContainer = white,
        background = bgDark0, onBackground = white,
        surface = bgDark1, onSurface = white,
        surfaceVariant = bgDark1, onSurfaceVariant = gray300,
        surfaceTint = Color.Transparent,
        surfaceContainerLowest = bgDark0,
        surfaceContainerLow = bgDark2,
        surfaceContainer = bgDark2,
        surfaceContainerHigh = bgDark3,
        surfaceContainerHighest = bgDark3,
        inverseSurface = gray50, inverseOnSurface = black, inversePrimary = key700,
        error = red800, onError = white,
        errorContainer = red1100, onErrorContainer = white,
        outline = gray536, outlineVariant = gray700,
        scrim = black
    )
}

private val LightZasColors = with(Palette) {
    ZasColors(
        textSecondary = gray600, border = gray500, divider = gray200,
        accent = key700, buttonText = key900, buttonBorder = key900,
        inputBackground = white, inputBorder = gray536,
        disabled = gray300, onDisabled = gray50, disabledText = gray300,
        destructive = red900, onDestructive = white, errorText = red900,
        selectedBackground = key100, onSelectedBackground = black,
        inverseBackground = gray900, inverseText = white, inverseAction = key300,
        statusbarText = black,
        statusbarHighlight = cyan100, statusbarSuccess = green100,
        statusbarWarning = yellow100, statusbarError = red100,
        notificationInfo = cyan900, notificationSuccess = green900,
        notificationWarning = yellow1000, notificationError = red900,
    )
}

private val DarkZasColors = with(Palette) {
    ZasColors(
        textSecondary = gray300, border = gray536, divider = gray700,
        accent = key300, buttonText = key300, buttonBorder = key300,
        inputBackground = bgDark0, inputBorder = gray500,
        disabled = gray700, onDisabled = gray300, disabledText = gray600,
        destructive = red800, onDestructive = white, errorText = red300,
        selectedBackground = key1000, onSelectedBackground = white,
        inverseBackground = gray50, inverseText = black, inverseAction = key700,
        statusbarText = white,
        statusbarHighlight = cyan1100, statusbarSuccess = green1100,
        statusbarWarning = yellow1200, statusbarError = red1100,
        notificationInfo = cyan300, notificationSuccess = green300,
        notificationWarning = yellow300, notificationError = red300,
    )
}

/**
 * 高コントラストモード（E-ink 端末用）。地を白、図を黒とし、中間色を使わない。
 * 選択中・強調は図と地の反転で示す。無効表示だけは通常どおりグレーで示す。
 */
private val EinkColors = with(Palette) {
    lightColorScheme(
        primary = black, onPrimary = white,
        primaryContainer = black, onPrimaryContainer = white,
        secondary = black, onSecondary = white,
        secondaryContainer = black, onSecondaryContainer = white,
        tertiary = black, onTertiary = white,
        tertiaryContainer = white, onTertiaryContainer = black,
        background = white, onBackground = black,
        surface = white, onSurface = black,
        surfaceVariant = white, onSurfaceVariant = black,
        surfaceTint = Color.Transparent,
        surfaceContainerLowest = white, surfaceContainerLow = white,
        surfaceContainer = white, surfaceContainerHigh = white, surfaceContainerHighest = white,
        inverseSurface = black, inverseOnSurface = white, inversePrimary = white,
        error = black, onError = white,
        errorContainer = white, onErrorContainer = black,
        outline = black, outlineVariant = black,
        scrim = black
    )
}

private val EinkZasColors = with(Palette) {
    ZasColors(
        textSecondary = black, border = black, divider = black,
        accent = black, buttonText = black, buttonBorder = black,
        inputBackground = white, inputBorder = black,
        disabled = gray536, onDisabled = white, disabledText = gray536,
        destructive = black, onDestructive = white, errorText = black,
        selectedBackground = black, onSelectedBackground = white,
        inverseBackground = black, inverseText = white, inverseAction = white,
        // 下部アプリ通知はもともと反転面（黒地に白）。失敗の通知だけ地に戻して（白地に黒）区別し、他は強調しない。
        statusbarText = black,
        statusbarHighlight = black, statusbarSuccess = black,
        statusbarWarning = black, statusbarError = white,
        notificationInfo = white, notificationSuccess = white,
        notificationWarning = white, notificationError = black,
    )
}

/** 高コントラストモードの地を黒、図を白とする組。配色がダークのときに使う。 */
private val EinkDarkColors = with(Palette) {
    darkColorScheme(
        primary = white, onPrimary = black,
        primaryContainer = white, onPrimaryContainer = black,
        secondary = white, onSecondary = black,
        secondaryContainer = white, onSecondaryContainer = black,
        tertiary = white, onTertiary = black,
        tertiaryContainer = black, onTertiaryContainer = white,
        background = black, onBackground = white,
        surface = black, onSurface = white,
        surfaceVariant = black, onSurfaceVariant = white,
        surfaceTint = Color.Transparent,
        surfaceContainerLowest = black, surfaceContainerLow = black,
        surfaceContainer = black, surfaceContainerHigh = black, surfaceContainerHighest = black,
        inverseSurface = white, inverseOnSurface = black, inversePrimary = black,
        error = white, onError = black,
        errorContainer = black, onErrorContainer = white,
        outline = white, outlineVariant = white,
        scrim = black
    )
}

private val EinkDarkZasColors = with(Palette) {
    ZasColors(
        textSecondary = white, border = white, divider = white,
        accent = white, buttonText = white, buttonBorder = white,
        inputBackground = black, inputBorder = white,
        disabled = gray536, onDisabled = black, disabledText = gray536,
        destructive = white, onDestructive = black, errorText = white,
        selectedBackground = white, onSelectedBackground = black,
        inverseBackground = white, inverseText = black, inverseAction = black,
        // 白地の組と同じく、下部アプリ通知は反転面（白地に黒）で、失敗の通知だけ地に戻して（黒地に白）区別する。
        statusbarText = white,
        statusbarHighlight = white, statusbarSuccess = white,
        statusbarWarning = white, statusbarError = black,
        notificationInfo = black, notificationSuccess = black,
        notificationWarning = black, notificationError = white,
    )
}

val LocalZasColors = staticCompositionLocalOf { LightZasColors }

object ZasTheme {
    val colors: ZasColors
        @Composable get() = LocalZasColors.current
}

// 14 未満は使わない（tokens.md「文字スタイル」）。Material の既定は 11〜12 の段階を含むため、全段階を置き換える。
// 行高は密度ごとに定め、サイズ・字間・太さは密度によらない。
private fun style(size: Int, lineHeight: Float, compactLineHeight: Float, letterSpacing: Float, bold: Boolean, compact: Boolean, font: FontFamily?) = TextStyle(
    fontSize = size.sp,
    lineHeight = (size * if (compact) compactLineHeight else lineHeight).sp,
    letterSpacing = letterSpacing.em,
    fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
    fontFamily = font
)

private fun zasTypography(compact: Boolean, font: FontFamily?): Typography {
    fun st(size: Int, lh: Float, clh: Float, ls: Float, bold: Boolean) = style(size, lh, clh, ls, bold, compact, font)
    // text-display は font-display の書体で、書体の設定では変えない（tokens.md「表示の設定」）。
    val display = style(48, 1.4f, 1.3f, 0f, bold = false, compact = compact, font = null)
    val heading1 = st(28, 1.5f, 1.4f, 0.01f, bold = true)
    val heading2 = st(20, 1.5f, 1.4f, 0.02f, bold = true)
    val heading3 = st(18, 1.6f, 1.4f, 0.02f, bold = true)
    val body = st(16, 1.7f, 1.5f, 0.02f, bold = false)
    val small = st(14, 1.3f, 1.2f, 0f, bold = false)
    return Typography(
        displayLarge = display,
        displayMedium = display,
        displaySmall = display,
        headlineLarge = heading1,
        headlineMedium = heading1,
        headlineSmall = heading2,
        titleLarge = heading2,
        titleMedium = heading3,
        titleSmall = st(16, 1.5f, 1.4f, 0.02f, bold = true),
        bodyLarge = body,
        bodyMedium = body,
        bodySmall = small,
        // text-oneline（ボタン等）。行高 1.0 では日本語の上下が詰まり、欄の高さの計算にも余裕が無いため 1.3 とする。
        // 詰めても 1.3 のままにする。ボタンの高さは最小の大きさで決まり、行高を詰めても並ぶ量は増えない。
        labelLarge = st(16, 1.3f, 1.3f, 0.02f, bold = false),
        labelMedium = small,
        labelSmall = small,
    )
}

/** 角の丸みのトークン。Material の部品には既定の形をテーマの Shapes から取らないものがあるため、shape 引数でも渡す。 */
object ZasShape {
    val card = SquircleShape(12.dp)
    val control = SquircleShape(8.dp)
    val chip = SquircleShape(6.dp)
}

private val MaterialShapes = Shapes(
    extraSmall = ZasShape.control, // 入力欄、メニュー、スナックバー
    small = ZasShape.chip,
    medium = ZasShape.card,
    large = ZasShape.card,
    extraLarge = ZasShape.card     // ダイアログ
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ZasDictTheme(
    einkMode: Boolean = false,
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    /** 文字の大きさ（font-scale）。sp で指定した全ての文字に掛かる。 */
    fontScale: Float = 1f,
    /** UI 倍率（ui-scale）。dp と sp の両方に掛かるため、文字・余白・寸法・角丸・アイコンがそろって比例する。 */
    uiScale: Float = 1f,
    /** 密度「詰める」。 */
    compactDensity: Boolean = false,
    /** 本文と UI の書体。null は端末の標準書体。 */
    uiFont: FontFamily? = null,
    content: @Composable () -> Unit
) {
    val colorScheme: ColorScheme
    val zasColors: ZasColors
    // 高コントラストモードの地の色は配色で決める（ライトなら白、ダークなら黒）。
    val dark = isDarkTheme(themeMode)
    when {
        einkMode && dark -> { colorScheme = EinkDarkColors; zasColors = EinkDarkZasColors }
        einkMode -> { colorScheme = EinkColors; zasColors = EinkZasColors }
        dark -> { colorScheme = DarkColors; zasColors = DarkZasColors }
        else -> { colorScheme = LightColors; zasColors = LightZasColors }
    }
    val typography = remember(compactDensity, uiFont) { zasTypography(compactDensity, uiFont) }
    val density = LocalDensity.current
    CompositionLocalProvider(
        LocalEinkMode provides einkMode,
        LocalCompactDensity provides compactDensity,
        LocalZasColors provides zasColors,
        // OS の表示サイズ・文字サイズの設定に、アプリの倍率を重ねる。sp は density と fontScale の積で px になるため、
        // ui-scale を density に掛ければ文字にも掛かり、fontScale には font-scale だけを掛ける。
        LocalDensity provides Density(density.density * uiScale, density.fontScale * fontScale)
    ) {
        val themed: @Composable () -> Unit = {
            MaterialTheme(
                colorScheme = colorScheme,
                typography = typography,
                shapes = MaterialShapes,
                content = content
            )
        }
        if (einkMode) {
            // 高コントラストモードではアニメーションを使わない。波紋と一緒に消えるフォーカス表示は einkFocusFrame で描く。
            CompositionLocalProvider(LocalRippleConfiguration provides null) {
                Box(Modifier.fillMaxSize().einkFocusFrame(onlyWhenWindowFocused = true)) { themed() }
            }
        } else {
            themed()
        }
    }
}

@Composable
fun isDarkTheme(themeMode: ThemeMode): Boolean = when {
    themeMode == ThemeMode.LIGHT -> false
    themeMode == ThemeMode.DARK -> true
    else -> isSystemInDarkTheme()
}
