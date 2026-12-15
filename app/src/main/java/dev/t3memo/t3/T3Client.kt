package dev.t3memo.t3

import android.content.Context
import android.net.Uri
import android.util.Base64
import androidx.browser.customtabs.CustomTabsIntent
import dev.t3memo.data.AgentModel
import dev.t3memo.data.Memo
import dev.t3memo.data.Prefs
import dev.t3memo.data.Project
import dev.t3memo.data.Vault
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.security.MessageDigest
import java.security.SecureRandom

class AuthRequired : Exception("Sign in required")
class ToolError(message: String) : Exception(message)

data class Launched(val threadId: String, val link: String?)

/** T3 Code remote MCP over Streamable HTTP, signed in with OAuth authorization code + PKCE. */
class T3Client(private val http: OkHttpClient, private val prefs: Prefs, private val vault: Vault) {
    private val json = Json { ignoreUnknownKeys = true }
    private val jsonType = "application/json".toMediaType()

    /** [onServerChanged] runs before the new sign-in is stored, when it is for a different server than the last one. */
    suspend fun signIn(context: Context, address: String, onServerChanged: suspend () -> Unit) = withContext(Dispatchers.IO) {
        val base = normalize(address)
        val resource = getJson("$base/.well-known/oauth-protected-resource/mcp")
        val issuer = resource["authorization_servers"]!!.jsonArray.first().jsonPrimitive.content.trimEnd('/')
        val meta = getJson("$issuer/.well-known/oauth-authorization-server")
        val registration = postJson(
            meta.string("registration_endpoint"),
            buildJsonObject {
                put("client_name", "T3 Memo")
                putJsonArray("redirect_uris") { add(JsonPrimitive(REDIRECT)) }
                put("token_endpoint_auth_method", "none")
                putJsonArray("grant_types") { add(JsonPrimitive("authorization_code")) }
                putJsonArray("response_types") { add(JsonPrimitive("code")) }
            },
        )
        val clientId = registration.string("client_id")
        val verifier = random(48)
        val challenge = b64(MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray()))
        val state = random(16)
        val mcp = resource["resource"]?.jsonPrimitive?.contentOrNull ?: "$base/mcp"

        ServerSocket(0, 4, InetAddress.getByName("127.0.0.1")).use { server ->
            server.soTimeout = 5 * 60_000
            val redirect = "http://127.0.0.1:${server.localPort}/callback"
            val url = Uri.parse(meta.string("authorization_endpoint")).buildUpon()
                .appendQueryParameter("response_type", "code")
                .appendQueryParameter("client_id", clientId)
                .appendQueryParameter("redirect_uri", redirect)
                .appendQueryParameter("code_challenge", challenge)
                .appendQueryParameter("code_challenge_method", "S256")
                .appendQueryParameter("state", state)
                .appendQueryParameter("resource", mcp)
                .appendQueryParameter("scope", "orchestration:read orchestration:operate")
                .build()
            withContext(Dispatchers.Main) { CustomTabsIntent.Builder().build().launchUrl(context, url) }

            val callback = awaitCallback(server)
            if (callback.getQueryParameter("state") != state) throw IOException("Sign-in was not started here")
            val code = callback.getQueryParameter("code")
                ?: throw IOException(callback.getQueryParameter("error") ?: "Sign-in denied")
            val form = FormBody.Builder()
                .add("grant_type", "authorization_code").add("code", code).add("client_id", clientId)
                .add("code_verifier", verifier).add("redirect_uri", redirect).add("resource", mcp).build()
            val token = http.newCall(Request.Builder().url(meta.string("token_endpoint")).post(form).build())
                .execute().use { parse(it.body!!.string()) }
            val access = token["access_token"]?.jsonPrimitive?.contentOrNull ?: throw IOException("Sign-in failed")
            // The old token must never meet the new address, nor the new token the old one.
            vault.token = null
            if (prefs.get().serverUrl.let { it.isNotBlank() && it != base }) onServerChanged()
            prefs.setServerUrl(base)
            vault.token = access
        }
        refresh()
    }

    suspend fun signOut() {
        vault.token = null
        prefs.setProjects(emptyList())
        prefs.setAgentModels(emptyList())
    }

    /** Caches projects and agent models so both can be picked while offline. */
    suspend fun refresh() = withContext(Dispatchers.IO) {
        val session = Session(prefs.get().serverUrl)
        val projects = session.call("t3_project_list", buildJsonObject { put("limit", 200) })["projects"]!!.jsonArray
            .map { it.jsonObject }.filter { it["archivedAt"]?.jsonPrimitive?.contentOrNull == null }
            .map { Project(it.string("id"), it.string("title")) }
        val models = session.call("orchestrator_capabilities", buildJsonObject {})["providers"]!!.jsonArray
            .map { it.jsonObject }
            .flatMap { provider ->
                provider["models"]!!.jsonArray.map { it.jsonObject }.map {
                    val id = it.string("id")
                    AgentModel(provider.string("providerInstanceId"), id, it["label"]?.jsonPrimitive?.contentOrNull ?: id)
                }
            }
        prefs.setProjects(projects)
        prefs.setAgentModels(models)
    }

    /** The memo id is the request id, so a retry after a lost response returns the same thread. */
    suspend fun launch(memo: Memo): Launched = withContext(Dispatchers.IO) {
        val settings = prefs.get()
        val args = buildJsonObject {
            if (memo.projectId.isNullOrBlank()) put("scratch", true) else put("projectId", memo.projectId)
            put("title", memo.text.lineSequence().first().take(60))
            put("message", memo.text)
            put("runtimeMode", settings.runtimeMode)
            put("clientRequestId", memo.id)
            settings.agentModel?.let {
                putJsonObject("modelSelection") {
                    put("instanceId", it.instanceId)
                    put("model", it.model)
                }
            }
        }
        val result = Session(settings.serverUrl).call("t3_thread_launch", args)
        Launched(result.string("threadId"), result["link"]?.jsonPrimitive?.contentOrNull)
    }

    private inner class Session(server: String) {
        private val url = "$server/mcp"
        private val token = vault.token ?: throw AuthRequired()
        private var id = 0
        private val sessionId: String?

        init {
            val (_, session) = rpc(
                "initialize",
                buildJsonObject {
                    put("protocolVersion", "2025-06-18")
                    putJsonObject("capabilities") {}
                    putJsonObject("clientInfo") {
                        put("name", "T3 Memo")
                        put("version", "0.1.0")
                    }
                },
                null,
            )
            sessionId = session
            rpc("notifications/initialized", null, sessionId, notification = true)
        }

        fun call(tool: String, args: JsonObject): JsonObject {
            val (result, _) = rpc(
                "tools/call",
                buildJsonObject {
                    put("name", tool)
                    put("arguments", args)
                },
                sessionId,
            )
            val text = result!!["content"]?.jsonArray?.firstOrNull()?.jsonObject?.get("text")?.jsonPrimitive?.contentOrNull
            if (result["isError"]?.jsonPrimitive?.contentOrNull == "true") {
                val message = runCatching { parse(text!!)["message"]!!.jsonPrimitive.content }.getOrNull()
                throw ToolError(message ?: text ?: "Request failed")
            }
            return result["structuredContent"]?.jsonObject ?: parse(text ?: "{}")
        }

        private fun rpc(method: String, params: JsonObject?, session: String?, notification: Boolean = false): Pair<JsonObject?, String?> {
            val body = buildJsonObject {
                put("jsonrpc", "2.0")
                if (!notification) put("id", ++id)
                put("method", method)
                if (params != null) put("params", params)
            }
            val request = Request.Builder().url(url)
                .header("Authorization", "Bearer $token")
                .header("Accept", "application/json, text/event-stream")
                .apply { if (session != null) header("Mcp-Session-Id", session) }
                .post(body.toString().toRequestBody(jsonType)).build()
            http.newCall(request).execute().use { response ->
                if (response.code == 401) {
                    vault.token = null
                    throw AuthRequired()
                }
                if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
                if (notification) return null to null
                val text = response.body!!.string()
                // Streamable HTTP may answer with one JSON document or an SSE stream.
                val payload = if (response.header("Content-Type").orEmpty().startsWith("text/event-stream")) {
                    text.lineSequence().last { it.startsWith("data:") }.removePrefix("data:")
                } else text
                val message = parse(payload)
                message["error"]?.let { throw ToolError(it.jsonObject["message"]?.jsonPrimitive?.contentOrNull ?: "Request failed") }
                return message["result"]!!.jsonObject to response.header("Mcp-Session-Id")
            }
        }
    }

    private fun awaitCallback(server: ServerSocket): Uri {
        while (true) {
            server.accept().use { socket ->
                // A local connection that sends nothing must not hold up the browser's callback.
                socket.soTimeout = 3_000
                val line = runCatching { socket.getInputStream().bufferedReader().readLine() }.getOrNull() ?: return@use
                val path = line.split(" ").getOrNull(1).orEmpty()
                val hit = path.startsWith("/callback")
                val body = if (hit) DONE_PAGE else ""
                socket.getOutputStream().write(
                    "HTTP/1.1 ${if (hit) "200 OK" else "404 Not Found"}\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: ${body.toByteArray().size}\r\nConnection: close\r\n\r\n$body".toByteArray(),
                )
                if (hit) return Uri.parse("http://127.0.0.1$path")
            }
        }
    }

    private fun getJson(url: String) = http.newCall(Request.Builder().url(url).build()).execute().use {
        if (!it.isSuccessful) throw IOException("HTTP ${it.code}")
        parse(it.body!!.string())
    }

    private fun postJson(url: String, body: JsonObject) =
        http.newCall(Request.Builder().url(url).post(body.toString().toRequestBody(jsonType)).build()).execute().use {
            if (!it.isSuccessful) throw IOException("HTTP ${it.code}")
            parse(it.body!!.string())
        }

    private fun parse(text: String): JsonObject = json.parseToJsonElement(text).jsonObject
    private fun JsonObject.string(key: String) = (this[key] as JsonElement).jsonPrimitive.content
    private fun random(bytes: Int) = b64(ByteArray(bytes).also { SecureRandom().nextBytes(it) })
    private fun b64(bytes: ByteArray) =
        Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)

    private fun normalize(address: String): String {
        val trimmed = address.trim().trimEnd('/').removeSuffix("/mcp")
        return if ("://" in trimmed) trimmed else "https://$trimmed"
    }

    private companion object {
        // T3 Code accepts any port on a registered loopback redirect.
        const val REDIRECT = "http://127.0.0.1/callback"
        const val DONE_PAGE =
            "<!doctype html><meta name=viewport content='width=device-width'>" +
                "<body style='font:16px sans-serif;display:grid;place-items:center;height:90vh'>" +
                "<a href='t3memo://done'>T3 Memo</a><script>location.replace('t3memo://done')</script>"
    }
}
