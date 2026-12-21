package com.zaslon.zasdict.data

import android.content.Context
import android.content.SharedPreferences
import com.zaslon.zasdict.domain.EditVocabulary
import com.zaslon.zasdict.ui.theme.ThemeMode

/**
 * 環境設定の永続化（デスクトップ版 settings.ini 相当）。
 * Android では端末ごとにアプリデータが分かれるため、PC名でのグループ分けは不要。
 */
class Prefs(context: Context) {

    private val sp: SharedPreferences =
        context.getSharedPreferences("zasdict_prefs", Context.MODE_PRIVATE)

    var lastDictionaryUri: String?
        get() = sp.getString("last_dictionary", null)
        set(value) = sp.edit().putString("last_dictionary", value).apply()

    /**
     * 文字の大きさ（font-scale）。見出し語だけでなく UI の全ての文字に掛かる。
     * 範囲を変えても古い保存値が残るため、読むときに範囲へ収める。
     */
    var fontScale: Float
        get() = sp.getFloat("font_scale", 1.0f).coerceIn(FONT_SCALE_MIN, FONT_SCALE_MAX)
        set(value) = sp.edit().putFloat("font_scale", value).apply()

    /** UI 倍率（ui-scale）。文字、余白、操作要素、アイコンをまとめて拡大・縮小する。 */
    var uiScale: Float
        get() = sp.getFloat("ui_scale", 1.0f).coerceIn(UI_SCALE_MIN, UI_SCALE_MAX)
        set(value) = sp.edit().putFloat("ui_scale", value).apply()

    /** 配色（端末の設定に従う／ライト／ダーク） */
    var themeMode: ThemeMode
        get() = ThemeMode.entries.find { it.name == sp.getString("theme_mode", null) }
            ?: ThemeMode.SYSTEM
        set(value) = sp.edit().putString("theme_mode", value.name).apply()

    /** 自動上書き保存 */
    var autoSave: Boolean
        get() = sp.getBoolean("auto_save", false)
        set(value) = sp.edit().putBoolean("auto_save", value).apply()

    /** Heksa（イジェール文字フォント）を有効にする */
    var idyerFont: Boolean
        get() = sp.getBoolean("idyer_font", false)
        set(value) = sp.edit().putBoolean("idyer_font", value).apply()

    /** E-inkモード（アニメーション・影を排除した白黒表示） */
    var einkMode: Boolean
        get() = sp.getBoolean("eink_mode", false)
        set(value) = sp.edit().putBoolean("eink_mode", value).apply()

    /** 密度「詰める」。余白と行の間を詰める。文字の大きさは変えない。 */
    var compactDensity: Boolean
        get() = sp.getBoolean("compact_density", false)
        set(value) = sp.edit().putBoolean("compact_density", value).apply()

    /** 本文と UI の書体（[SystemFontCatalog.key]）。null は端末の標準書体。 */
    var uiFontKey: String?
        get() = sp.getString("ui_font_key", null)
        set(value) = if (value == null) sp.edit().remove("ui_font_key").apply()
                     else sp.edit().putString("ui_font_key", value).apply()

    /**
     * 関係と内容欄の種類。保存してあるのは設定画面で書いた文で、読めなくなっていたら既定に戻す。
     * 既定の値を後から変えても、書き換えていない端末に届くよう、既定のままなら保存しない。
     */
    var vocabulary: EditVocabulary
        get() {
            val rel = sp.getString("relations_text", null)
            val types = sp.getString("content_types_text", null)
            if (rel == null && types == null) return EditVocabulary.DEFAULT
            val r = EditVocabulary.parse(rel ?: EditVocabulary.DEFAULT.relationText, types ?: EditVocabulary.DEFAULT.contentTypeText)
            return (r as? EditVocabulary.Result.Ok)?.vocabulary ?: EditVocabulary.DEFAULT
        }
        set(value) {
            val e = sp.edit()
            if (value.reciprocal == EditVocabulary.DEFAULT.reciprocal) e.remove("relations_text")
            else e.putString("relations_text", value.relationText)
            if (value.contentTypes == EditVocabulary.DEFAULT.contentTypes) e.remove("content_types_text")
            else e.putString("content_types_text", value.contentTypeText)
            e.apply()
        }

    /** 検索モード・スコープの保持 */
    var searchMode: String
        get() = sp.getString("search_mode", "前方") ?: "前方"
        set(value) = sp.edit().putString("search_mode", value).apply()

    var searchScope: String
        get() = sp.getString("search_scope", "見出し語・訳語") ?: "見出し語・訳語"
        set(value) = sp.edit().putString("search_scope", value).apply()

    // ------------------------------------------------------------------
    // ストレージモード
    // ------------------------------------------------------------------

    var storageMode: StorageMode
        get() = StorageMode.entries.find { it.name == sp.getString("storage_mode", "LOCAL") }
            ?: StorageMode.LOCAL
        set(value) = sp.edit().putString("storage_mode", value.name).apply()

    // ------------------------------------------------------------------
    // Dropbox 認証情報
    // ------------------------------------------------------------------

    var dropboxAppKey: String
        get() = sp.getString("dropbox_app_key", "") ?: ""
        set(value) = sp.edit().putString("dropbox_app_key", value).apply()

    var dropboxAccessToken: String?
        get() = sp.getString("dropbox_access_token", null)
        set(value) = sp.edit().putString("dropbox_access_token", value).apply()

    var dropboxRefreshToken: String?
        get() = sp.getString("dropbox_refresh_token", null)
        set(value) = sp.edit().putString("dropbox_refresh_token", value).apply()

    /** アクセストークンの有効期限（エポックミリ秒） */
    var dropboxTokenExpiry: Long
        get() = sp.getLong("dropbox_token_expiry", 0L)
        set(value) = sp.edit().putLong("dropbox_token_expiry", value).apply()

    var dropboxDisplayName: String?
        get() = sp.getString("dropbox_display_name", null)
        set(value) = sp.edit().putString("dropbox_display_name", value).apply()

    // ------------------------------------------------------------------
    // Dropbox ファイルパス
    // ------------------------------------------------------------------

    /** Dropbox上の辞書JSONファイルのパス（例: /zasdict/dictionary.json） */
    var dropboxDictPath: String?
        get() = sp.getString("dropbox_dict_path", null)
        set(value) = sp.edit().putString("dropbox_dict_path", value).apply()

    var dropboxDictName: String?
        get() = sp.getString("dropbox_dict_name", null)
        set(value) = sp.edit().putString("dropbox_dict_name", value).apply()

    /** Dropbox上のchangelog CSVパス（辞書パスから自動生成） */
    var dropboxChangelogPath: String?
        get() = sp.getString("dropbox_changelog_path", null)
        set(value) = sp.edit().putString("dropbox_changelog_path", value).apply()

    /**
     * ローカルキャッシュにDropboxへ未アップロードの変更があるか。
     * アプリが強制終了されてもこのフラグで未同期を検知できる。
     */
    var dropboxHasPendingUpload: Boolean
        get() = sp.getBoolean("dropbox_pending_upload", false)
        set(value) = sp.edit().putBoolean("dropbox_pending_upload", value).apply()

    // ------------------------------------------------------------------
    // GitHub 認証情報
    // ------------------------------------------------------------------

    /** Personal Access Token（repo スコープが必要） */
    var githubToken: String?
        get() = sp.getString("github_token", null)
        set(value) = sp.edit().putString("github_token", value).apply()

    var githubOwner: String?
        get() = sp.getString("github_owner", null)
        set(value) = sp.edit().putString("github_owner", value).apply()

    var githubRepo: String?
        get() = sp.getString("github_repo", null)
        set(value) = sp.edit().putString("github_repo", value).apply()

    /** 対象ブランチ（デフォルト: main） */
    var githubBranch: String
        get() = sp.getString("github_branch", "main") ?: "main"
        set(value) = sp.edit().putString("github_branch", value).apply()

    var githubDisplayName: String?
        get() = sp.getString("github_display_name", null)
        set(value) = sp.edit().putString("github_display_name", value).apply()

    // ------------------------------------------------------------------
    // GitHub ファイルパス
    // ------------------------------------------------------------------

    var githubDictPath: String?
        get() = sp.getString("github_dict_path", null)
        set(value) = sp.edit().putString("github_dict_path", value).apply()

    var githubDictName: String?
        get() = sp.getString("github_dict_name", null)
        set(value) = sp.edit().putString("github_dict_name", value).apply()

    var githubChangelogPath: String?
        get() = sp.getString("github_changelog_path", null)
        set(value) = sp.edit().putString("github_changelog_path", value).apply()

    var githubHasPendingUpload: Boolean
        get() = sp.getBoolean("github_pending_upload", false)
        set(value) = sp.edit().putBoolean("github_pending_upload", value).apply()

    // ------------------------------------------------------------------
    // Box 認証情報
    // ------------------------------------------------------------------

    var boxClientId: String
        get() = sp.getString("box_client_id", "") ?: ""
        set(value) = sp.edit().putString("box_client_id", value).apply()

    var boxClientSecret: String
        get() = sp.getString("box_client_secret", "") ?: ""
        set(value) = sp.edit().putString("box_client_secret", value).apply()

    var boxAccessToken: String?
        get() = sp.getString("box_access_token", null)
        set(value) = sp.edit().putString("box_access_token", value).apply()

    var boxRefreshToken: String?
        get() = sp.getString("box_refresh_token", null)
        set(value) = sp.edit().putString("box_refresh_token", value).apply()

    var boxTokenExpiry: Long
        get() = sp.getLong("box_token_expiry", 0L)
        set(value) = sp.edit().putLong("box_token_expiry", value).apply()

    var boxDisplayName: String?
        get() = sp.getString("box_display_name", null)
        set(value) = sp.edit().putString("box_display_name", value).apply()

    // ------------------------------------------------------------------
    // Box ファイル情報
    // ------------------------------------------------------------------

    /** Box上の辞書ファイル ID */
    var boxDictFileId: String?
        get() = sp.getString("box_dict_file_id", null)
        set(value) = sp.edit().putString("box_dict_file_id", value).apply()

    /** 辞書ファイルが置かれているフォルダ ID */
    var boxDictFolderId: String?
        get() = sp.getString("box_dict_folder_id", null)
        set(value) = sp.edit().putString("box_dict_folder_id", value).apply()

    var boxDictName: String?
        get() = sp.getString("box_dict_name", null)
        set(value) = sp.edit().putString("box_dict_name", value).apply()

    var boxChangelogFileId: String?
        get() = sp.getString("box_changelog_file_id", null)
        set(value) = sp.edit().putString("box_changelog_file_id", value).apply()

    /** changelog を配置するフォルダ ID（明示的に変更されていない場合は boxDictFolderId と同じ） */
    var boxChangelogFolderId: String?
        get() = sp.getString("box_changelog_folder_id", null)
        set(value) = sp.edit().putString("box_changelog_folder_id", value).apply()

    var boxHasPendingUpload: Boolean
        get() = sp.getBoolean("box_pending_upload", false)
        set(value) = sp.edit().putBoolean("box_pending_upload", value).apply()

    // ------------------------------------------------------------------
    // ZpDIC Online API
    // ------------------------------------------------------------------

    /** ZpDIC Online API キー（SharedPreferences に保存。リポジトリには含まれない） */
    var zpdicApiKey: String?
        get() = sp.getString("zpdic_api_key", null)
        set(value) = if (value == null) sp.edit().remove("zpdic_api_key").apply()
                     else sp.edit().putString("zpdic_api_key", value).apply()

    companion object {
        // 範囲と選択肢は ZasDesignSystem tokens.md「表示の設定」に従う。
        // 1.0 未満は画面に並ぶ量を増やしたいユーザが自ら選ぶためのもので、デザインは 1.0 で行う。
        /** 倍率 1.0 のときの本文の大きさ。文字の大きさの選択肢は、倍率でなく本文の大きさで示す。 */
        const val BODY_SIZE = 16
        const val BODY_SIZE_MIN = 10
        const val BODY_SIZE_MAX = 32
        const val BODY_SIZE_STEP = 2
        const val FONT_SCALE_MIN = BODY_SIZE_MIN.toFloat() / BODY_SIZE
        const val FONT_SCALE_MAX = BODY_SIZE_MAX.toFloat() / BODY_SIZE
        const val UI_SCALE_MIN = 0.75f
        const val UI_SCALE_MAX = 2.0f
        const val UI_SCALE_STEP = 0.25f
    }
}
