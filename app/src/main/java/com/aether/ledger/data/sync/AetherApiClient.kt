package com.aether.ledger.data.sync

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.net.HttpURLConnection
import java.net.URL

data class ApiResult(
    val statusCode: Int,
    val ok: Boolean,
    val data: JsonObject? = null,
    val errorMessage: String? = null,
)

/**
 * Lightweight zero-dependency HTTPS client talking to Aether Ledger's Cloudflare Worker API.
 * Reuses the exact Aether Codex JWT + refresh token contract.
 */
object AetherApiClient {
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun request(
        baseUrl: String,
        path: String,
        method: String = "GET",
        bodyJson: String? = null,
        bearerToken: String? = null,
    ): ApiResult = withContext(Dispatchers.IO) {
        val cleanBase = baseUrl.trim().trimEnd('/')
        if (cleanBase.isEmpty()) {
            return@withContext ApiResult(0, false, errorMessage = "Server URL not configured.")
        }
        val conn = (URL("$cleanBase$path").openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 12_000
            readTimeout = 20_000
            setRequestProperty("Accept", "application/json")
            if (!bearerToken.isNullOrBlank()) {
                setRequestProperty("Authorization", "Bearer $bearerToken")
            }
            if (bodyJson != null) {
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
            }
        }
        try {
            if (bodyJson != null) {
                conn.outputStream.use { it.write(bodyJson.toByteArray(Charsets.UTF_8)) }
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val raw = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            val parsed = runCatching { json.parseToJsonElement(raw).jsonObject }.getOrNull()
            val success = parsed?.get("success")?.jsonPrimitive?.booleanOrNull == true && code in 200..299
            if (success) {
                ApiResult(code, true, data = parsed?.get("data")?.jsonObject)
            } else {
                val errMsg = parsed?.get("error")?.jsonObject?.get("message")?.jsonPrimitive?.content
                    ?: "HTTP $code"
                ApiResult(code, false, errorMessage = errMsg)
            }
        } catch (e: Exception) {
            ApiResult(0, false, errorMessage = e.message ?: "Network error")
        } finally {
            conn.disconnect()
        }
    }

    fun buildPushPayload(
        deviceId: String,
        mutationsJsonArray: JsonArray,
    ): String = """{"device_id":${json.encodeToString(kotlinx.serialization.serializer(), deviceId)},"mutations":$mutationsJsonArray}"""
}
