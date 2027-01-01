package ru.rbarty.ymusence.shared

import com.google.gson.Gson
import com.google.gson.JsonObject
import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonParser
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import java.util.zip.GZIPInputStream

/**
 * Structured, user-safe diagnostic for failed Supabase requests.
 * Never includes request headers, access tokens, API keys, or request bodies.
 */
class SupabaseRequestException(
    val method: String,
    val endpoint: String,
    val httpStatus: Int,
    val serverCode: String?,
    val serverDetails: String?,
    val serverHint: String?,
    message: String
) : IllegalStateException(
    buildString {
        append(message)
        append(" (HTTP ").append(httpStatus).append(")")
        serverCode?.takeIf { it.isNotBlank() }?.let { append("\\nCode: ").append(it) }
        serverDetails?.takeIf { it.isNotBlank() }?.let { append("\\nDetails: ").append(it) }
        serverHint?.takeIf { it.isNotBlank() }?.let { append("\\nHint: ").append(it) }
        append("\\nRequest: ").append(method).append(" ").append(endpoint)
    }
) {
    companion object {
        fun fromResponse(
            method: String,
            endpoint: String,
            status: Int,
            responseBody: String,
            fallback: String
        ): SupabaseRequestException {
            val json = runCatching { JsonParser.parseString(responseBody).asJsonObject }.getOrNull()
            fun field(name: String): String? = json?.get(name)
                ?.takeUnless { it.isJsonNull }?.let { runCatching { it.asString }.getOrNull() }
            val message = field("message") ?: field("error_description")
                ?: field("error") ?: fallback
            return SupabaseRequestException(
                method, endpoint, status,
                field("code"), field("details"), field("hint"), message
            )
        }
    }
}

/** Supabase Auth + owner-only listening-history storage. */
data class UserSettingsSnapshot(val settingsJson: String, val updatedAt: String)

class UserSettingsConflictException : IllegalStateException("Cloud settings changed on another device.")

class SupabaseAccountClient(
    private val projectUrl: String = PROJECT_URL,
    private val publishableKey: String = PUBLISHABLE_KEY,
    private val connectTimeoutMs: Int = 12_000,
    private val readTimeoutMs: Int = 60_000
) {
    private val gson = Gson()
    private val refreshLock = Any()
    private val refreshResults = LinkedHashMap<String, AccountSession>()

    /** Lightweight startup probe; does not require an authenticated user session. */
    fun checkServiceAvailability(): Boolean = runCatching {
        requestRaw(
            "${projectUrl.trimEnd('/')}/auth/v1/health",
            "GET",
            null,
            bearer = null
        )
        true
    }.getOrDefault(false)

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
    fun refreshIfNeeded(session: AccountSession, leewaySeconds: Long = 120L): AccountSession =
        synchronized(refreshLock) {
            val now = System.currentTimeMillis() / 1000L
            // Check the rotation cache first: another coroutine may already have
            // replaced this token even if this caller's old expiry timestamp looks valid.
            val cached = refreshResults[session.refreshToken]
            if (cached != null && cached.expiresAtEpochSeconds > now + leewaySeconds) {
                return@synchronized cached
            }
            if (session.expiresAtEpochSeconds > now + leewaySeconds) return@synchronized session

            // Several app jobs can notice expiry at the same time. Supabase
            // rotates refresh tokens, so serialize refreshes and reuse the result
            // for every coroutine still holding the same previous token.
            val tokenToRefresh = cached?.refreshToken ?: session.refreshToken
            val refreshed = refreshSession(tokenToRefresh)
            refreshResults[session.refreshToken] = refreshed
            while (refreshResults.size > 8) {
                refreshResults.remove(refreshResults.keys.first())
            }
            refreshed
        }

    fun saveListeningHistory(session: AccountSession, historyJson: String) {
        val history = JsonParser.parseString(historyJson).asJsonObject
        val body = JsonObject().apply {
            addProperty("user_id", session.userId)
            add("history", history)
            // Postgres DEFAULT does not update updated_at on conflict UPDATE.
            // Send it explicitly so other devices can detect changes cheaply.
            addProperty("updated_at", java.time.Instant.now().toString())
        }
        request(
            "${projectUrl.trimEnd('/')}/rest/v1/rmusence_user_listening_stats?on_conflict=user_id",
            "POST", body, session.accessToken,
            extraHeaders = mapOf("Prefer" to "resolution=merge-duplicates,return=minimal"),
            readTimeoutOverrideMs = HISTORY_TRANSFER_TIMEOUT_MS
        )
    }

    fun loadListeningHistory(session: AccountSession): String? {
        // Prefer the day-partitioned store. Each response is capped to a small
        // page, so restoring a long history never depends on one huge JSONB row.
        val days = JsonObject()
        val pageSize = 50
        var offset = 0
        while (true) {
            val url = "${projectUrl.trimEnd('/')}/rest/v1/rmusence_user_listening_history_days" +
                "?select=day,history_day&user_id=eq.${urlEncode(session.userId)}" +
                "&order=day.asc&limit=$pageSize&offset=$offset"
            val rows = JsonParser.parseString(requestRaw(url, "GET", null, session.accessToken)).asJsonArray
            rows.forEach { element ->
                val row = element.asJsonObject
                val day = row.get("day")?.takeUnless { it.isJsonNull }?.asString ?: return@forEach
                val dayJson = row.get("history_day")?.takeUnless { it.isJsonNull } ?: return@forEach
                days.add(day, dayJson)
            }
            if (rows.size() < pageSize) break
            offset += rows.size()
        }
        if (days.size() > 0) {
            return JsonObject().apply {
                addProperty("format", "rmusence-listening-history")
                addProperty("version", 1)
                add("history", JsonObject().apply { add("days", days) })
            }.toString()
        }

        // Compatibility with accounts that have not yet been migrated.
        val legacyUrl = "${projectUrl.trimEnd('/')}/rest/v1/rmusence_user_listening_stats" +
            "?select=history&user_id=eq.${urlEncode(session.userId)}&limit=1"
        val response = requestRaw(
            legacyUrl, "GET", null, session.accessToken,
            readTimeoutOverrideMs = HISTORY_TRANSFER_TIMEOUT_MS
        )
        val rows = JsonParser.parseString(response).asJsonArray
        if (rows.size() == 0) return null
        return gson.toJson(rows[0].asJsonObject.get("history"))
    }

    /** Lightweight change check; avoids downloading the full JSON history every sync cycle. */
    fun loadListeningHistoryUpdatedAt(session: AccountSession): String? {
        val url = "${projectUrl.trimEnd('/')}/rest/v1/rmusence_user_listening_stats" +
            "?select=updated_at&user_id=eq.${urlEncode(session.userId)}&limit=1"
        val rows = JsonParser.parseString(requestRaw(url, "GET", null, session.accessToken)).asJsonArray
        if (rows.size() == 0) return null
        return rows[0].asJsonObject.get("updated_at")?.takeUnless { it.isJsonNull }?.asString
    }

    /** Fetches only per-day version stamps; the actual history payload is fetched on demand. */
    fun loadListeningHistoryDayVersions(session: AccountSession): Map<String, String> {
        val versions = linkedMapOf<String, String>()
        val pageSize = 500
        var offset = 0
        while (true) {
            val url = "${projectUrl.trimEnd('/')}/rest/v1/rmusence_user_listening_history_days" +
                "?select=day,updated_at&user_id=eq.${urlEncode(session.userId)}" +
                "&order=day.asc&limit=$pageSize&offset=$offset"
            val rows = JsonParser.parseString(requestRaw(url, "GET", null, session.accessToken)).asJsonArray
            rows.forEach { element ->
                val row = element.asJsonObject
                val day = row.get("day")?.takeUnless { it.isJsonNull }?.asString ?: return@forEach
                val updatedAt = row.get("updated_at")?.takeUnless { it.isJsonNull }?.asString ?: return@forEach
                versions[day] = updatedAt
            }
            if (rows.size() < pageSize) break
            offset += rows.size()
        }
        return versions
    }

    /** Downloads one changed day instead of the user's complete history document. */
    fun loadListeningHistoryDay(session: AccountSession, day: String): String? {
        val url = "${projectUrl.trimEnd('/')}/rest/v1/rmusence_user_listening_history_days" +
            "?select=history_day&user_id=eq.${urlEncode(session.userId)}&day=eq.${urlEncode(day)}&limit=1"
        val rows = JsonParser.parseString(requestRaw(url, "GET", null, session.accessToken)).asJsonArray
        if (rows.size() == 0) return null
        return gson.toJson(rows[0].asJsonObject.get("history_day"))
    }

    /**
     * Downloads a bounded set of changed history days in batches. This avoids
     * one HTTP round-trip per day when restoring a device with a long history.
     */
    fun loadListeningHistoryDays(session: AccountSession, requestedDays: Collection<String>): Map<String, String> {
        val validDays = requestedDays.distinct().filter { it.matches(Regex("\\d{4}-\\d{2}-\\d{2}")) }
        if (validDays.isEmpty()) return emptyMap()

        val result = linkedMapOf<String, String>()
        validDays.chunked(HISTORY_DAY_BATCH_SIZE).forEach { batch ->
            val dayFilter = "in.(${batch.joinToString(",")})"
            val url = "${projectUrl.trimEnd('/')}/rest/v1/rmusence_user_listening_history_days" +
                "?select=day,history_day&user_id=eq.${urlEncode(session.userId)}" +
                "&day=${urlEncode(dayFilter)}"
            val rows = JsonParser.parseString(
                requestRaw(
                    url, "GET", null, session.accessToken,
                    readTimeoutOverrideMs = HISTORY_TRANSFER_TIMEOUT_MS
                )
            ).asJsonArray
            rows.forEach { element ->
                val row = element.asJsonObject
                val day = row.get("day")?.takeUnless { it.isJsonNull }?.asString ?: return@forEach
                val historyDay = row.get("history_day")?.takeUnless { it.isJsonNull } ?: return@forEach
                result[day] = gson.toJson(historyDay)
            }
        }
        return result
    }

    /** Splits an exported history backup into bounded per-day uploads. */
    fun saveListeningHistoryAsDays(session: AccountSession, historyJson: String): String {
        val history = JsonParser.parseString(historyJson).asJsonObject
            .getAsJsonObject("history")
        val daysObject = history?.getAsJsonObject("days")
            ?: throw IllegalArgumentException("Listening history has no day buckets")
        val days = linkedMapOf<String, String>()
        daysObject.entrySet().forEach { (day, value) ->
            days[day] = gson.toJson(value)
        }
        return saveListeningHistoryDays(session, days)
    }

    /** Upserts changed day buckets in small batches to keep requests bounded. */
    fun saveListeningHistoryDays(session: AccountSession, days: Map<String, String>): String {
        if (days.isEmpty()) return java.time.Instant.now().toString()
        val updatedAt = java.time.Instant.now().toString()
        days.entries.toList().chunked(25).forEach { batch ->
            val body = JsonArray()
            batch.forEach { (day, raw) ->
                val dayObject = JsonParser.parseString(raw).asJsonObject
                body.add(JsonObject().apply {
                    addProperty("user_id", session.userId)
                    addProperty("day", day)
                    add("history_day", dayObject)
                    addProperty("updated_at", updatedAt)
                })
            }
            val url = "${projectUrl.trimEnd('/')}/rest/v1/rmusence_user_listening_history_days?on_conflict=user_id,day"
            requestRaw(
                url, "POST", body, session.accessToken,
                extraHeaders = mapOf("Prefer" to "resolution=merge-duplicates,return=minimal"),
                readTimeoutOverrideMs = HISTORY_TRANSFER_TIMEOUT_MS
            )
        }
        return updatedAt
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
        val url = "${projectUrl.trimEnd('/')}/rest/v1/rpc/rmusence_compare_and_set_user_settings"
        val response = if (expectedUpdatedAt.isNullOrBlank()) {
            // The first snapshot has no version yet. Prefer the one-argument
            // compatibility RPC so PostgREST does not have to resolve a JSON null
            // across overloaded signatures. Older deployments may expose only the
            // two-argument function, so fall back only when that signature is absent.
            val initialBody = JsonObject().apply { add("p_settings", settings) }
            try {
                request(url, "POST", initialBody, session.accessToken)
            } catch (error: SupabaseRequestException) {
                if (error.serverCode != "PGRST202") throw error
                val legacyBody = JsonObject().apply {
                    add("p_settings", settings)
                    add("p_expected_updated_at", com.google.gson.JsonNull.INSTANCE)
                }
                request(url, "POST", legacyBody, session.accessToken)
            }
        } else {
            val versionedBody = JsonObject().apply {
                add("p_settings", settings)
                addProperty("p_expected_updated_at", expectedUpdatedAt)
            }
            request(url, "POST", versionedBody, session.accessToken)
        }
        val row = response.asJsonArray.firstOrNull()?.asJsonObject
            ?: throw UserSettingsConflictException()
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

    /** Inserts a yearly snapshot without replacing an existing archive entry. */
    fun saveWrappedSnapshot(session: AccountSession, year: Int, snapshotJson: String) {
        require(year in 2000..9999)
        val snapshot = JsonParser.parseString(snapshotJson).asJsonObject
        val body = JsonObject().apply {
            addProperty("user_id", session.userId)
            addProperty("year", year)
            add("snapshot", snapshot)
        }
        requestRaw(
            "${projectUrl.trimEnd('/')}/rest/v1/rmusence_user_wrapped?on_conflict=user_id,year",
            "POST", body, session.accessToken,
            extraHeaders = mapOf("Prefer" to "resolution=ignore-duplicates,return=minimal")
        )
    }

    /** Loads immutable yearly snapshots belonging to the authenticated account. */
    fun loadWrappedArchive(session: AccountSession): Map<Int, String> {
        val url = "${projectUrl.trimEnd('/')}/rest/v1/rmusence_user_wrapped" +
            "?select=year,snapshot&user_id=eq.${urlEncode(session.userId)}&order=year.desc"
        val rows = JsonParser.parseString(requestRaw(url, "GET", null, session.accessToken)).asJsonArray
        return rows.associate { element ->
            val row = element.asJsonObject
            row.get("year").asInt to gson.toJson(row.get("snapshot"))
        }
    }

    data class CloudLibraryStreamTrack(
        val trackId: String,
        val title: String,
        val artist: String,
        val streamUrl: String,
        val artworkUrl: String?,
        val addedAt: String,
        val updatedAt: String,
        val deletedAt: String? = null
    )

    data class CloudLibraryTrack(
        val id: String,
        val title: String,
        val artist: String,
        val album: String?,
        val mimeType: String,
        val storagePath: String,
        val updatedAt: String,
        val deletedAt: String? = null
    )

    /** Lists only the signed-in user's personal media library metadata. */
    fun loadPersonalLibrary(session: AccountSession): List<CloudLibraryTrack> {
        val tracks = mutableListOf<CloudLibraryTrack>()
        val pageSize = 500
        var offset = 0
        while (true) {
            val url = "${projectUrl.trimEnd('/')}/rest/v1/rmusence_library_tracks" +
                "?select=id,title,artist,album,mime_type,storage_path,updated_at,deleted_at" +
                "&user_id=eq.${urlEncode(session.userId)}&order=id.asc&limit=$pageSize&offset=$offset"
            val rows = JsonParser.parseString(
                requestRaw(url, "GET", null, session.accessToken)
            ).asJsonArray
            rows.forEach { element ->
                val row = element.asJsonObject
                tracks += CloudLibraryTrack(
                    id = row.get("id").asString,
                    title = row.get("title").asString,
                    artist = row.get("artist").asString,
                    album = row.get("album")?.takeUnless { it.isJsonNull }?.asString,
                    mimeType = row.get("mime_type").asString,
                    storagePath = row.get("storage_path").asString,
                    updatedAt = row.get("updated_at").asString,
                    deletedAt = row.get("deleted_at")?.takeUnless { it.isJsonNull }?.asString
                )
            }
            if (rows.size() < pageSize) break
            offset += rows.size()
        }
        return tracks
    }

    /** Lists the signed-in user's streaming catalogue entries (metadata only). */
    fun loadPersonalLibraryStreams(session: AccountSession): List<CloudLibraryStreamTrack> {
        val tracks = mutableListOf<CloudLibraryStreamTrack>()
        val pageSize = 500
        var offset = 0
        while (true) {
            val url = "${projectUrl.trimEnd('/')}/rest/v1/rmusence_library_streams" +
                "?select=track_id,title,artist,stream_url,artwork_url,added_at,updated_at,deleted_at" +
                "&user_id=eq.${urlEncode(session.userId)}&order=track_id.asc&limit=$pageSize&offset=$offset"
            val rows = JsonParser.parseString(
                requestRaw(url, "GET", null, session.accessToken)
            ).asJsonArray
            rows.forEach { element ->
                val row = element.asJsonObject
                val trackId = row.get("track_id").asString
                val streamUrl = row.get("stream_url").asString
                val remoteId = streamUrl.substringAfter("/tracks/", "").substringBefore("/stream")
                if (!streamUrl.startsWith("https://api.audius.co/v1/tracks/") ||
                    remoteId.isBlank() ||
                    !remoteId.all { it.isLetterOrDigit() || it == '-' || it == '_' } ||
                    trackId != "audius-$remoteId"
                ) return@forEach
                tracks += CloudLibraryStreamTrack(
                    trackId = trackId,
                    title = row.get("title").asString,
                    artist = row.get("artist").asString,
                    streamUrl = streamUrl,
                    artworkUrl = row.get("artwork_url")?.takeUnless { it.isJsonNull }?.asString,
                    addedAt = row.get("added_at").asString,
                    updatedAt = row.get("updated_at").asString,
                    deletedAt = row.get("deleted_at")?.takeUnless { it.isJsonNull }?.asString
                )
            }
            if (rows.size() < pageSize) break
            offset += rows.size()
        }
        return tracks
    }

    /** Upserts stream metadata only; audio itself remains hosted by Audius. */
    fun savePersonalLibraryStream(session: AccountSession, track: CloudLibraryStreamTrack) {
        val remoteId = track.streamUrl.substringAfter("/tracks/", "").substringBefore("/stream")
        require(track.streamUrl.startsWith("https://api.audius.co/v1/tracks/"))
        require(remoteId.isNotBlank() && remoteId.all { it.isLetterOrDigit() || it == '-' || it == '_' })
        require(track.trackId == "audius-$remoteId")
        require(track.artworkUrl.isNullOrBlank() || track.artworkUrl.startsWith("https://"))
        val body = JsonObject().apply {
            addProperty("user_id", session.userId)
            addProperty("track_id", track.trackId)
            addProperty("title", track.title.take(240).ifBlank { "Unknown track" })
            addProperty("artist", track.artist.take(240))
            addProperty("stream_url", track.streamUrl)
            if (track.artworkUrl.isNullOrBlank()) {
                add("artwork_url", com.google.gson.JsonNull.INSTANCE)
            } else {
                addProperty("artwork_url", track.artworkUrl)
            }
            addProperty(
                "added_at",
                track.addedAt.ifBlank { java.time.Instant.now().toString() }
            )
            add("deleted_at", com.google.gson.JsonNull.INSTANCE)
        }
        request(
            "${projectUrl.trimEnd('/')}/rest/v1/rmusence_library_streams?on_conflict=user_id,track_id",
            "POST", body, session.accessToken,
            extraHeaders = mapOf("Prefer" to "resolution=merge-duplicates,return=minimal")
        )
    }

    /** Keeps a tombstone so deleted stream entries do not reappear on another device. */
    fun deletePersonalLibraryStream(session: AccountSession, trackId: String) {
        require(trackId.startsWith("audius-"))
        val tombstone = JsonObject().apply {
            addProperty("deleted_at", java.time.Instant.now().toString())
        }
        requestRaw(
            "${projectUrl.trimEnd('/')}/rest/v1/rmusence_library_streams?track_id=eq.${urlEncode(trackId)}&user_id=eq.${urlEncode(session.userId)}",
            "PATCH", tombstone, session.accessToken
        )
    }

    /** Uploads a media object to the private account-scoped Storage bucket. */
    fun uploadPersonalLibraryFile(session: AccountSession, storagePath: String, bytes: ByteArray, mimeType: String) {
        storageRequest(
            "${projectUrl.trimEnd('/')}/storage/v1/object/rmusence-library/${storagePath.split('/').joinToString("/") { urlEncode(it) }}",
            "POST", bytes, session.accessToken, mimeType,
            mapOf("x-upsert" to "true")
        )
    }

    fun downloadPersonalLibraryFile(session: AccountSession, storagePath: String): ByteArray {
        return storageRequest(
            "${projectUrl.trimEnd('/')}/storage/v1/object/rmusence-library/${storagePath.split('/').joinToString("/") { urlEncode(it) }}",
            "GET", null, session.accessToken, null, emptyMap()
        )
    }

    fun savePersonalLibraryTrack(session: AccountSession, track: CloudLibraryTrack) {
        val body = JsonObject().apply {
            addProperty("id", track.id)
            addProperty("user_id", session.userId)
            addProperty("title", track.title)
            addProperty("artist", track.artist)
            if (track.album == null) add("album", com.google.gson.JsonNull.INSTANCE) else addProperty("album", track.album)
            addProperty("mime_type", track.mimeType)
            addProperty("storage_path", track.storagePath)
            add("deleted_at", com.google.gson.JsonNull.INSTANCE)
        }
        request(
            "${projectUrl.trimEnd('/')}/rest/v1/rmusence_library_tracks?on_conflict=id",
            "POST", body, session.accessToken,
            extraHeaders = mapOf("Prefer" to "resolution=merge-duplicates,return=minimal")
        )
    }

    fun deletePersonalLibraryTrack(session: AccountSession, trackId: String, storagePath: String) {
        // Keep a cloud tombstone so other devices cannot re-upload a deleted local copy.
        val tombstone = JsonObject().apply {
            addProperty("deleted_at", java.time.Instant.now().toString())
        }
        requestRaw(
            "${projectUrl.trimEnd('/')}/rest/v1/rmusence_library_tracks?id=eq.${urlEncode(trackId)}&user_id=eq.${urlEncode(session.userId)}",
            "PATCH", tombstone, session.accessToken
        )
        if (storagePath.isNotBlank()) removePersonalLibraryFiles(session, listOf(storagePath))
    }

    private fun removePersonalLibraryFiles(session: AccountSession, paths: List<String>) {
        paths.filter { it.isNotBlank() }.distinct().chunked(1000).forEach { batch ->
            val body = JsonObject().apply {
                add("prefixes", gson.toJsonTree(batch))
            }
            storageRequest(
                "${projectUrl.trimEnd('/')}/storage/v1/object/rmusence-library",
                "DELETE", gson.toJson(body).toByteArray(Charsets.UTF_8),
                session.accessToken, "application/json", emptyMap()
            )
        }
    }

    private fun listPersonalLibraryStoragePaths(session: AccountSession): List<String> {
        val paths = mutableListOf<String>()
        var offset = 0
        while (true) {
            val body = JsonObject().apply {
                addProperty("prefix", session.userId)
                addProperty("limit", 1000)
                addProperty("offset", offset)
                add("sortBy", gson.toJsonTree(mapOf("column" to "name", "order" to "asc")))
            }
            val response = storageRequest(
                "${projectUrl.trimEnd('/')}/storage/v1/object/list/rmusence-library",
                "POST", gson.toJson(body).toByteArray(Charsets.UTF_8),
                session.accessToken, "application/json", emptyMap()
            )
            val entries = JsonParser.parseString(response.toString(Charsets.UTF_8)).asJsonArray
            val names = entries.mapNotNull { item ->
                item.asJsonObject.get("name")?.takeUnless { it.isJsonNull }?.asString
            }
            paths += names.map { "${session.userId}/$it" }
            if (entries.size() < 1000) break
            offset += entries.size()
        }
        return paths
    }

    private fun storageRequest(
        url: String,
        method: String,
        body: ByteArray?,
        bearer: String,
        contentType: String?,
        extraHeaders: Map<String, String>
    ): ByteArray {
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = method
            connection.connectTimeout = connectTimeoutMs
            connection.readTimeout = readTimeoutMs
            connection.setRequestProperty("apikey", publishableKey)
            connection.setRequestProperty("Authorization", "Bearer $bearer")
            connection.setRequestProperty("Accept", "application/json")
            connection.setRequestProperty("Accept-Encoding", "gzip")
            contentType?.let { connection.setRequestProperty("Content-Type", it) }
            extraHeaders.forEach { (key, value) -> connection.setRequestProperty(key, value) }
            if (body != null) {
                connection.doOutput = true
                connection.setFixedLengthStreamingMode(body.size)
                connection.outputStream.use { it.write(body) }
            }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val bytes = stream?.use { it.readBytes() } ?: ByteArray(0)
            if (status !in 200..299) {
                throw SupabaseRequestException.fromResponse(
                    method = method,
                    endpoint = URL(url).path,
                    status = status,
                    responseBody = bytes.toString(Charsets.UTF_8),
                    fallback = "Media library request failed"
                )
            }
            return bytes
        } finally {
            connection.disconnect()
        }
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
        // Supabase explicitly requires Storage API deletion; deleting storage.objects
        // through SQL only removes metadata and leaves the underlying object orphaned.
        val objectPaths = listPersonalLibraryStoragePaths(session)
        removePersonalLibraryFiles(session, objectPaths)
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
        body: JsonElement?,
        bearer: String?,
        extraHeaders: Map<String, String> = emptyMap(),
        readTimeoutOverrideMs: Int = readTimeoutMs
    ): com.google.gson.JsonElement {
        val raw = requestRaw(url, method, body, bearer, extraHeaders, readTimeoutOverrideMs)
        return JsonParser.parseString(raw)
    }

    private fun requestRaw(
        url: String,
        method: String,
        body: JsonElement?,
        bearer: String?,
        extraHeaders: Map<String, String> = emptyMap(),
        readTimeoutOverrideMs: Int = readTimeoutMs
    ): String {
        val connection = (URL(url).openConnection() as HttpURLConnection)
        try {
            connection.requestMethod = method
            connection.connectTimeout = connectTimeoutMs
            connection.readTimeout = readTimeoutOverrideMs.coerceAtLeast(readTimeoutMs)
            connection.setRequestProperty("apikey", publishableKey)
            connection.setRequestProperty("Authorization", "Bearer ${bearer ?: publishableKey}")
            connection.setRequestProperty("Accept", "application/json")
            connection.setRequestProperty("Accept-Encoding", "gzip")
            extraHeaders.forEach { (key, value) -> connection.setRequestProperty(key, value) }
            if (body != null) {
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json")
                connection.outputStream.use { it.write(gson.toJson(body).toByteArray(Charsets.UTF_8)) }
            }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val decodedStream = if (connection.contentEncoding.equals("gzip", ignoreCase = true) && stream != null) GZIPInputStream(stream) else stream
            val response = decodedStream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (status !in 200..299) {
                throw SupabaseRequestException.fromResponse(
                    method = method,
                    endpoint = URL(url).path,
                    status = status,
                    responseBody = response,
                    fallback = "Account request failed"
                )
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
        private const val HISTORY_TRANSFER_TIMEOUT_MS = 120_000
        private const val HISTORY_DAY_BATCH_SIZE = 25
        const val REDIRECT_URI = "rmusence://auth/callback"
        private const val PROJECT_URL = "https://jkhzyymsmdtrziithhyf.supabase.co"
        private const val PUBLISHABLE_KEY = "sb_publishable_H82hbVmw9FM1WI26cgp4Sg_1rRBH7lJ"
    }
}
