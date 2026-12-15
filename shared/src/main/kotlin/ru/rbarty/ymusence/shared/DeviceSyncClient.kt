package ru.rbarty.ymusence.shared

import com.google.gson.Gson
import com.google.gson.JsonObject
import java.net.HttpURLConnection
import java.net.URL
import java.security.SecureRandom

/**
 * Supabase RPC client for code-based device pairing and profile/settings sync.
 * The device token is supplied by the platform secure-storage layer and is never
 * written to disk by this class.
 */
class DeviceSyncClient(
    private val projectUrl: String = PROJECT_URL,
    private val publishableKey: String = PUBLISHABLE_KEY,
    private val connectTimeoutMs: Int = 12_000,
    private val readTimeoutMs: Int = 15_000
) {
    private val gson = Gson()

    fun createDeviceToken(): String {
        val bytes = ByteArray(32)
        SecureRandom().nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(it) }
    }

    fun registerDevice(deviceToken: String, platform: String): SyncSnapshot {
        val response = rpc(
            "ym_sync_register_device",
            JsonObject().apply {
                addProperty("p_device_token", deviceToken)
                addProperty("p_platform", platform)
            }
        )
        return response.toSnapshot()
    }

    fun createPairCode(deviceToken: String, platform: String): PairingCode {
        val response = rpc(
            "ym_sync_create_pair_code",
            JsonObject().apply {
                addProperty("p_device_token", deviceToken)
                addProperty("p_platform", platform)
            }
        )
        return PairingCode(
            code = response.get("code")?.asString ?: error("Pairing code missing"),
            expiresInSeconds = response.get("expires_in_seconds")?.asInt ?: 300
        )
    }

    fun redeemPairCode(code: String, newDeviceToken: String, platform: String): SyncSnapshot {
        val response = rpc(
            "ym_sync_redeem_pair_code",
            JsonObject().apply {
                addProperty("p_code", code.filterNot(Char::isWhitespace).uppercase())
                addProperty("p_new_device_token", newDeviceToken)
                addProperty("p_platform", platform)
            }
        )
        return response.toSnapshot()
    }

    fun fetchState(deviceToken: String): SyncSnapshot {
        val response = rpc(
            "ym_sync_get_state",
            JsonObject().apply { addProperty("p_device_token", deviceToken) }
        )
        return response.toSnapshot()
    }

    fun pushState(deviceToken: String, payload: JsonObject, expectedRevision: Long): SyncWriteResult {
        val response = rpc(
            "ym_sync_put_state",
            JsonObject().apply {
                addProperty("p_device_token", deviceToken)
                add("p_payload", payload)
                addProperty("p_expected_revision", expectedRevision)
            }
        )
        return SyncWriteResult(
            conflict = response.get("conflict")?.asBoolean ?: false,
            snapshot = response.toSnapshot()
        )
    }

    fun disconnectDevice(deviceToken: String): Boolean {
        val response = rpc(
            "ym_sync_disconnect_device",
            JsonObject().apply { addProperty("p_device_token", deviceToken) }
        )
        return response.get("disconnected")?.asBoolean ?: false
    }

    fun pushState(deviceToken: String, payloadJson: String, expectedRevision: Long): SyncWriteResult {
        val payload = runCatching { gson.fromJson(payloadJson, JsonObject::class.java) }
            .getOrNull() ?: throw DeviceSyncException("Invalid local sync payload.")
        return pushState(deviceToken, payload, expectedRevision)
    }

    fun revokeDevice(deviceToken: String, targetDeviceId: String): Boolean {
        val response = rpc(
            "ym_sync_revoke_device",
            JsonObject().apply {
                addProperty("p_device_token", deviceToken)
                addProperty("p_target_device_id", targetDeviceId)
            }
        )
        return response.get("revoked")?.asBoolean ?: false
    }

    private fun rpc(function: String, body: JsonObject): JsonObject {
        val connection = (URL("${projectUrl.trimEnd('/')}/rest/v1/rpc/$function")
            .openConnection() as HttpURLConnection)
        try {
            connection.requestMethod = "POST"
            connection.connectTimeout = connectTimeoutMs
            connection.readTimeout = readTimeoutMs
            connection.doOutput = true
            connection.setRequestProperty("apikey", publishableKey)
            connection.setRequestProperty("Authorization", "Bearer $publishableKey")
            connection.setRequestProperty("Content-Type", "application/json")
            connection.setRequestProperty("Accept", "application/json")
            connection.outputStream.use { it.write(gson.toJson(body).toByteArray(Charsets.UTF_8)) }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val raw = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (status !in 200..299) {
                val message = runCatching {
                    gson.fromJson(raw, JsonObject::class.java)?.get("message")?.asString
                }.getOrNull()
                throw DeviceSyncException(message ?: "Sync request failed (HTTP $status).", status)
            }
            return gson.fromJson(raw, JsonObject::class.java)
                ?: throw DeviceSyncException("Sync server returned an empty response.")
        } finally {
            connection.disconnect()
        }
    }

    private fun JsonObject.toSnapshot(): SyncSnapshot = SyncSnapshot(
        deviceId = get("device_id")?.takeUnless { it.isJsonNull }?.asString,
        syncGroupId = get("sync_group_id")?.asString.orEmpty(),
        revision = get("revision")?.asLong ?: 0L,
        payload = getAsJsonObject("payload") ?: JsonObject()
    )

    companion object {
        private const val PROJECT_URL = "https://jkhzyymsmdtrziithhyf.supabase.co"
        private const val PUBLISHABLE_KEY = "sb_publishable_H82hbVmw9FM1WI26cgp4Sg_1rRBH7lJ"
    }
}

data class PairingCode(val code: String, val expiresInSeconds: Int)

data class SyncSnapshot(
    val deviceId: String?,
    val syncGroupId: String,
    val revision: Long,
    val payload: JsonObject
)

data class SyncWriteResult(val conflict: Boolean, val snapshot: SyncSnapshot)

class DeviceSyncException(message: String, val httpStatus: Int? = null) : Exception(message)
