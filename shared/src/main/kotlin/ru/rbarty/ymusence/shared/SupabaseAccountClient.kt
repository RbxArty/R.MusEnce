package ru.rbarty.ymusence.shared

import com.google.gson.Gson
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

/** Supabase Auth + owner-only listening-history storage. */
data class UserSettingsSnapshot(val settingsJson: String, val updatedAt: String)

class UserSettingsConflictException : IllegalStateException("Cloud settings changed on another device.")

class SupabaseAccountClient(
    private val projectUrl: String = PROJECT_URL,
    private val publishableKey: String = PUBLISHABLE_KEY,
    private val connectTimeoutMs: Int = 12_000,
    private val readTimeoutMs: Int = 20_000
) {
    private val gson = Gson()

    data class OAuthRequest(val url: String, val verifier: String)
    data class AccountSession(
        val accessToken: String,
        val refreshToken: String,
        val expiresAtEpochSeconds: Long,
        val userId: String,
        val email: String?,
        val avatarUrl: String? = null
    )

    fun createGoogleOAuthRequest(redirectUri: String): OAuthRequest {
        val verifier = base64Url(randomBytes(32))
        val challenge = base64Url(MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.UTF_8)))
        val query = listOf(
            "provider" to "google",
            "redirect_to" to redirectUri,
            "code_challenge" to challenge,
            "code_challenge_method" to "s256",
            "apikey" to publishableKey
        ).joinToString("&") { (key, value) ->
            urlEncode(key) + "=" + urlEncode(value)
        }
        return OAuthRequest("${projectUrl.trimEnd('/')}/auth/v1/authorize?$query", verifier)
    }

    fun exchangeAuthorizationCode(code: String, verifier: String): AccountSession {
        val body = JsonObject().apply {
            addProperty("auth_code", code)
            addProperty("code_verifier", verifier)
        }
        return parseSession(request(
            "${projectUrl.trimEnd('/')}/auth/v1/token?grant_type=pkce",
            "POST", body, bearer = null
        ).asJsonObject)
    }

    fun refreshSession(refreshToken: String): AccountSession {
        val body = JsonObject().apply { addProperty("refresh_token", refreshToken) }
        return parseSession(request(
            "${projectUrl.trimEnd('/')}/auth/v1/token?grant_type=refresh_token",
            "POST", body, bearer = null
        ).asJsonObject)
    }

    /** Refresh before expiry so background sync does not keep using an expired access token. */
    fun refreshIfNeeded(session: AccountSession, leewaySeconds: Long = 120L): AccountSession {
        val now = System.currentTimeMillis() / 1000L
        return if (session.expiresAtEpochSeconds <= now + leewaySeconds) {
            refreshSession(session.refreshToken)
        } else session
    }

    fun saveListeningHistory(session: AccountSession, historyJson: String) {
        val history = JsonParser.parseString(historyJson).asJsonObject
        val body = JsonObject().apply {
            addProperty("user_id", session.userId)
            add("history", history)
        }
        request(
            "${projectUrl.trimEnd('/')}/rest/v1/rmusence_user_listening_stats?on_conflict=user_id",
            "POST", body, session.accessToken,
            extraHeaders = mapOf("Prefer" to "resolution=merge-duplicates,return=minimal")
        )
    }

    fun loadListeningHistory(session: AccountSession): String? {
        val url = "${projectUrl.trimEnd('/')}/rest/v1/rmusence_user_listening_stats" +
            "?select=history&user_id=eq.${urlEncode(session.userId)}&limit=1"
        val response = requestRaw(url, "GET", null, session.accessToken)
        val rows = JsonParser.parseString(response).asJsonArray
        if (rows.size() == 0) return null
        return gson.toJson(rows[0].asJsonObject.get("history"))
    }

    /**
     * Stores account-level application preferences. Device permissions and
     * per-device app allowlists must never be included in this JSON object.
     */
    fun saveUserSettings(
        session: AccountSession,
        settingsJson: String,
        expectedUpdatedAt: String? = null
    ): UserSettingsSnapshot {
        val settings = JsonParser.parseString(settingsJson).asJsonObject
        val body = JsonObject().apply {
            addProperty("user_id", session.userId)
            add("settings", settings)
        }
        val baseUrl = "${projectUrl.trimEnd('/')}/rest/v1/rmusence_user_settings"
        val url: String
        val requestBody: JsonObject
        val headers: Map<String, String>
        if (expectedUpdatedAt.isNullOrBlank()) {
            // Initial seed. Keep upsert semantics for accounts with no snapshot yet.
            url = "$baseUrl?on_conflict=user_id"
            requestBody = body
            headers = mapOf("Prefer" to "resolution=merge-duplicates,return=representation")
        } else {
            // Use an atomic server-side compare-and-set; do not rely on client clock ordering.
            url = "${projectUrl.trimEnd('/')}/rest/v1/rpc/rmusence_compare_and_set_user_settings"
            requestBody = JsonObject().apply {
                add("p_settings", settings)
                addProperty("p_expected_updated_at", expectedUpdatedAt)
            }
            headers = emptyMap()
        }
        val response = request(url, "POST", requestBody, session.accessToken, extraHeaders = headers)
        val row = response.asJsonArray.firstOrNull()?.asJsonObject
            ?: if (expectedUpdatedAt.isNullOrBlank()) {
                throw IllegalStateException("Settings save returned no row.")
            } else {
                throw UserSettingsConflictException()
            }
        return UserSettingsSnapshot(
            settingsJson = gson.toJson(row.get("settings")),
            updatedAt = row.get("updated_at")?.asString.orEmpty()
        )
    }

    /** Returns null when this account has not synchronized preferences yet. */
    fun loadUserSettings(session: AccountSession): UserSettingsSnapshot? {
        val url = "${projectUrl.trimEnd('/')}/rest/v1/rmusence_user_settings" +
            "?select=settings,updated_at&user_id=eq.${urlEncode(session.userId)}&limit=1"
        val response = requestRaw(url, "GET", null, session.accessToken)
        val rows = JsonParser.parseString(response).asJsonArray
        if (rows.size() == 0) return null
        val row = rows[0].asJsonObject
        val settings = row.get("settings")
        if (settings == null || settings.isJsonNull || !settings.isJsonObject) {
            throw IllegalStateException("Account settings are malformed.")
        }
        return UserSettingsSnapshot(
            settingsJson = gson.toJson(settings),
            updatedAt = row.get("updated_at")?.asString.orEmpty()
        )
    }

    fun registerGlobalUser(session: AccountSession): Long {
        val response = request(
            "${projectUrl.trimEnd('/')}/rest/v1/rpc/rmusence_register_global_user",
            "POST", JsonObject(), session.accessToken
        )
        return response.asLong
    }

    fun globalUserCount(session: AccountSession? = null): Long {
        val url = "${projectUrl.trimEnd('/')}/rest/v1/rpc/rmusence_global_user_count"
        val response = request(url, "POST", JsonObject(), session?.accessToken)
        return response.asLong
    }

    fun deleteMyCloudData(session: AccountSession) {
        request(
            "${projectUrl.trimEnd('/')}/rest/v1/rpc/rmusence_delete_my_cloud_data",
            "POST", JsonObject(), session.accessToken
        )
    }

    private fun parseSession(json: JsonObject): AccountSession {
        val user = json.getAsJsonObject("user") ?: error("Supabase did not return an authenticated user.")
        val access = json.get("access_token")?.asString ?: error("Missing access token.")
        val refresh = json.get("refresh_token")?.asString ?: error("Missing refresh token.")
        val expiresIn = json.get("expires_in")?.asLong ?: 3600L
        val userId = user.get("id")?.asString ?: error("Missing account ID.")
        val email = user.get("email")?.takeUnless { it.isJsonNull }?.asString
        val metadata = user.getAsJsonObject("user_metadata")
        val avatarUrl = metadata?.let {
            it.get("picture")?.takeUnless { value -> value.isJsonNull }?.asString
                ?: it.get("avatar_url")?.takeUnless { value -> value.isJsonNull }?.asString
        }
        return AccountSession(access, refresh, System.currentTimeMillis() / 1000L + expiresIn, userId, email, avatarUrl)
    }

    private fun request(
        url: String,
        method: String,
        body: JsonObject?,
        bearer: String?,
        extraHeaders: Map<String, String> = emptyMap()
    ): com.google.gson.JsonElement {
        val raw = requestRaw(url, method, body, bearer, extraHeaders)
        return JsonParser.parseString(raw)
    }

    private fun requestRaw(
        url: String,
        method: String,
        body: JsonObject?,
        bearer: String?,
        extraHeaders: Map<String, String> = emptyMap()
    ): String {
        val connection = (URL(url).openConnection() as HttpURLConnection)
        try {
            connection.requestMethod = method
            connection.connectTimeout = connectTimeoutMs
            connection.readTimeout = readTimeoutMs
            connection.setRequestProperty("apikey", publishableKey)
            connection.setRequestProperty("Authorization", "Bearer ${bearer ?: publishableKey}")
            connection.setRequestProperty("Accept", "application/json")
            extraHeaders.forEach { (key, value) -> connection.setRequestProperty(key, value) }
            if (body != null) {
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json")
                connection.outputStream.use { it.write(gson.toJson(body).toByteArray(Charsets.UTF_8)) }
            }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val response = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (status !in 200..299) {
                val detail = runCatching { JsonParser.parseString(response).asJsonObject.get("message")?.asString }.getOrNull()
                throw IllegalStateException(detail ?: "Account request failed (HTTP $status).")
            }
            return response
        } finally {
            connection.disconnect()
        }
    }

    private fun randomBytes(size: Int) = ByteArray(size).also { SecureRandom().nextBytes(it) }
    private fun base64Url(bytes: ByteArray) = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    private fun urlEncode(value: String) = URLEncoder.encode(value, "UTF-8")

    companion object {
        const val REDIRECT_URI = "rmusence://auth/callback"
        private const val PROJECT_URL = "https://jkhzyymsmdtrziithhyf.supabase.co"
        private const val PUBLISHABLE_KEY = "sb_publishable_H82hbVmw9FM1WI26cgp4Sg_1rRBH7lJ"
    }
}
