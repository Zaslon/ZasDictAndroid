package com.zaslon.zasdict

import com.zaslon.zasdict.data.GitHubApiClient
import com.zaslon.zasdict.data.GitHubBase
import com.zaslon.zasdict.data.GitHubBaseStore
import com.zaslon.zasdict.data.HttpStatusException
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class GitHubSyncTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val requests = mutableListOf<Request>()

    /** [remoteSha] はブランチの先端にある d.json の sha。null は無い。 */
    private fun commit(baseSha: String?, remoteSha: String?) {
        requests.clear()
        val http = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request().also { requests.add(it) }
            val path = request.url.encodedPath
            val (code, body) = when {
                path.contains("/contents/") -> if (remoteSha == null) 404 to "{}" else 200 to """{"sha":"$remoteSha"}"""
                path.contains("/git/ref/") -> 200 to """{"object":{"sha":"c1"}}"""
                else -> 200 to """{"sha":"x","tree":{"sha":"t1"}}"""
            }
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(code).message("")
                .body(body.toResponseBody("application/json".toMediaType())).build()
        }.build()
        GitHubApiClient(http).commitFiles("tok", "o", "r", "main", listOf(GitHubApiClient.FileChange("d.json", "{}", baseSha)), "m")
    }

    @Test
    fun commit_stopsWhenTheFileChangedSinceTheLastSync() {
        for (baseSha in listOf("s1", null)) {
            val e = assertThrows(HttpStatusException::class.java) { commit(baseSha, "s2") }
            assertEquals(409, e.code)
            assertTrue(requests.all { it.method == "GET" })
            assertEquals("c1", requests.last().url.queryParameter("ref"))
        }
    }

    @Test
    fun commit_goesThroughWhenNothingWouldBeLost() {
        commit("s1", "s1")
        assertEquals("PATCH", requests.last().method)
        commit(null, null)
        commit("s1", GitHubApiClient.blobSha("{}"))
    }

    @Test
    fun blobSha_matchesGit() {
        assertEquals("9e26dfeeb6e641a33dae4961196235bdb965b21b", GitHubApiClient.blobSha("{}"))
    }

    @Test
    fun base_isReadOnlyForTheSameTarget() {
        val store = GitHubBaseStore(File(folder.root, "base.json"))
        val target = GitHubBaseStore.Target("o", "r", "main", "d.json")
        assertNull(store.read(target))

        store.write(target, GitHubBase("{\"a\":1}", "s1", null, null, null))
        val written = GitHubBase("{}", "s2", "c.csv", "h\n", "s3")
        store.write(target, written)

        assertEquals(written, store.read(target))
        assertNull(store.read(target.copy(branch = "other")))
    }
}
