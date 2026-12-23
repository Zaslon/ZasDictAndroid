package com.zaslon.zasdict.data

import org.json.JSONException
import org.json.JSONObject
import java.io.File
import java.io.IOException

/** 最後に同期した時点の GitHub 側の内容。端末と GitHub のどちらが変えたのかを見分ける基準にする。 */
data class GitHubBase(
    val dict: String,
    /** 取得した版の blob の sha。null は分からない。 */
    val dictSha: String?,
    /** [csv] を取ったリポジトリ内のパス。設定で変えられるので、違うパスの内容と比べないよう一緒に控える。 */
    val csvPath: String?,
    val csv: String?,
    val csvSha: String?
)

/** [GitHubBase] を 1 つだけ端末内に置く（端末が持つ GitHub の辞書も 1 つだけなので）。 */
class GitHubBaseStore(private val file: File) {

    data class Target(val owner: String, val repo: String, val branch: String, val path: String)

    /** 別の辞書のものしか無い・読めないときは null。 */
    fun read(target: Target): GitHubBase? {
        val json = try {
            JSONObject(file.readText())
        } catch (_: IOException) {
            return null
        } catch (_: JSONException) {
            return null
        }
        fun text(key: String): String? = if (json.isNull(key)) null else json.optString(key)
        if (Target(text("owner") ?: "", text("repo") ?: "", text("branch") ?: "", text("path") ?: "") != target) return null
        return GitHubBase(text("dict") ?: return null, text("dictSha"), text("csvPath"), text("csv"), text("csvSha"))
    }

    fun write(target: Target, base: GitHubBase) {
        val json = JSONObject()
            .put("owner", target.owner).put("repo", target.repo).put("branch", target.branch).put("path", target.path)
            .put("dict", base.dict).put("dictSha", base.dictSha)
            .put("csvPath", base.csvPath).put("csv", base.csv).put("csvSha", base.csvSha)
        val tmp = File(file.path + ".tmp")
        tmp.writeText(json.toString())
        if (!tmp.renameTo(file)) throw IOException("最後に同期した版を保存できませんでした")
    }
}
