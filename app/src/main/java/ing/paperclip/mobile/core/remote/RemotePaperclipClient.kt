package ing.paperclip.mobile.core.remote

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.MediaType.Companion.toMediaType
import java.io.IOException

@Serializable
data class RemoteCompanySummary(val id: String, val name: String, val status: String = "active")

@Serializable
data class RemoteHealthResult(val ok: Boolean, val version: String = "unknown", val message: String = "")

/**
 * Optional companion client for connecting to an upstream full Paperclip server
 * (Node.js + PostgreSQL) when the user wants to control a PC/cloud instance alongside
 * the standalone on-device mobile core.
 */
class RemotePaperclipClient(
    private val httpClient: OkHttpClient,
    private val json: Json = Json { ignoreUnknownKeys = true; isLenient = true },
) {
    suspend fun checkHealth(baseUrl: String, token: String?): RemoteHealthResult = withContext(Dispatchers.IO) {
        val url = "${normalizeBase(baseUrl)}/api/health"
        val req = Request.Builder().url(url).applyAuth(token).get().build()
        httpClient.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                return@withContext RemoteHealthResult(false, message = "HTTP ${resp.code}: ${body.take(160)}")
            }
            val version = runCatching {
                json.parseToJsonElement(body).jsonObject["version"]?.jsonPrimitive?.content
            }.getOrNull() ?: "ok"
            RemoteHealthResult(true, version = version, message = "Connected")
        }
    }

    suspend fun fetchCompanies(baseUrl: String, token: String?): List<RemoteCompanySummary> = withContext(Dispatchers.IO) {
        val url = "${normalizeBase(baseUrl)}/api/companies"
        val req = Request.Builder().url(url).applyAuth(token).get().build()
        httpClient.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) throw IOException("HTTP ${resp.code}: ${body.take(200)}")
            val arr = json.parseToJsonElement(body).jsonArray
            arr.mapNotNull { elem ->
                val obj = elem.jsonObject
                val id = obj["id"]?.jsonPrimitive?.content ?: return@mapNotNull null
                val name = obj["name"]?.jsonPrimitive?.content ?: return@mapNotNull null
                val status = obj["status"]?.jsonPrimitive?.content ?: "active"
                RemoteCompanySummary(id, name, status)
            }
        }
    }

    suspend fun decideRemoteApproval(baseUrl: String, token: String?, approvalId: String, approve: Boolean): Boolean =
        withContext(Dispatchers.IO) {
            val action = if (approve) "approve" else "reject"
            val url = "${normalizeBase(baseUrl)}/api/approvals/$approvalId/$action"
            val req = Request.Builder()
                .url(url)
                .applyAuth(token)
                .post("{}".toRequestBody("application/json".toMediaType()))
                .build()
            httpClient.newCall(req).execute().use { it.isSuccessful }
        }

    private fun Request.Builder.applyAuth(token: String?): Request.Builder = apply {
        if (!token.isNullOrBlank()) header("Authorization", "Bearer ${token.trim()}")
    }

    private fun normalizeBase(baseUrl: String): String = baseUrl.trim().trimEnd('/')
}
