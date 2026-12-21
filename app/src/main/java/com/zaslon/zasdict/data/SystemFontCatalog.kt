package com.zaslon.zasdict.data

import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.fonts.FontStyle
import android.graphics.fonts.SystemFonts
import android.os.Build
import java.io.File

/** 書体の選択肢 1 つ。[key] を設定に保存する。 */
data class SystemFontOption(val key: String, val label: String)

/**
 * 端末に入っている書体のうち、日本語の字形を持つもの（tokens.md「表示の設定」）。
 * 書体の一覧を得る API は Android 10（API 29）から。それより前の端末では一覧を出せない。
 */
object SystemFontCatalog {

    val isSupported: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q

    /**
     * 1 つの .ttc に日中韓の書体が入っていることがあり、ファイルだけでは書体が決まらないため、
     * キーは「パス#ファイル内の番号」とする。
     */
    fun key(path: String, ttcIndex: Int) = "$path#$ttcIndex"

    fun list(): List<SystemFontOption> {
        if (!isSupported) return emptyList()
        return listQ()
    }

    @androidx.annotation.RequiresApi(Build.VERSION_CODES.Q)
    private fun listQ(): List<SystemFontOption> {
        val paint = Paint()
        return SystemFonts.getAvailableFonts()
            .asSequence()
            .filter { it.style.weight == FontStyle.FONT_WEIGHT_NORMAL && it.style.slant == FontStyle.FONT_SLANT_UPRIGHT }
            .mapNotNull { font ->
                val file = font.file ?: return@mapNotNull null
                // 端末の代替書体を混ぜずに作る。混ぜると、どの書体でも代替書体の字形で hasGlyph が真になる。
                val typeface = try {
                    Typeface.CustomFallbackBuilder(android.graphics.fonts.FontFamily.Builder(font).build()).build()
                } catch (e: Exception) { return@mapNotNull null }
                paint.typeface = typeface
                if (!paint.hasGlyph("あ") || !paint.hasGlyph("漢")) return@mapNotNull null
                val locale = font.localeList.toLanguageTags()
                val name = file.nameWithoutExtension
                SystemFontOption(key(file.path, font.ttcIndex), if (locale.isEmpty()) name else "$name（$locale）")
            }
            .distinctBy { it.key }
            .sortedBy { it.label }
            .toList()
    }

    /** 読めない（端末の更新で書体が消えた等）ときは null を返し、端末の標準書体で表示させる。 */
    fun load(key: String): Typeface? {
        val i = key.lastIndexOf('#')
        if (i < 0) return null
        val file = File(key.substring(0, i))
        val index = key.substring(i + 1).toIntOrNull() ?: return null
        if (!file.exists()) return null
        return try { Typeface.Builder(file).setTtcIndex(index).build() } catch (e: Exception) { null }
    }
}
