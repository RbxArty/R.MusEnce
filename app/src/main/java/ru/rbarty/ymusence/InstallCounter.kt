package ru.rbarty.ymusence

import java.net.HttpURLConnection
import java.net.URL
import org.json.JSONObject

/**
 * Registers this app installation and retrieves the aggregate installation count.
 * The Supabase publishable key is intentionally a client-side key; table access is
 * restricted by RLS and the database function exposes only this narrow operation.
 */
internal object InstallCounter {
    private const val PROJECT_URL = "https://jkhzyymsmdtrziithhyf.supabase.co"
    private const val PUBLISHABLE_KEY = "sb_publishable_H82hbVmw9FM1WI26cgp4Sg_1rRBH7lJ"

    fun registerDeviceAndGet(deviceIdHash: String): Long {
        val connection = (URL("$PROJECT_URL/rest/v1/rpc/register_app_device").openConnection() as HttpURLConnection)
        try {
            connection.requestMethod = "POST"
            connection.connectTimeout = 12_000
            connection.readTimeout = 12_000
            connection.doOutput = true
            connection.setRequestProperty("apikey", PUBLISHABLE_KEY)
            connection.setRequestProperty("Authorization", "Bearer $PUBLISHABLE_KEY")
            connection.setRequestProperty("Content-Type", "application/json")
            connection.setRequestProperty("Accept", "application/json")
            val body = JSONObject().put("p_device_id_hash", deviceIdHash).toString()
            connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val response = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (status !in 200..299) {
                throw IllegalStateException("Supabase device request failed: HTTP $status")
            }
            return response.trim().toLongOrNull()
                ?: throw IllegalStateException("Supabase returned an invalid device count")
        } finally {
            connection.disconnect()
        }
    }

    fun registerAndGet(installId: String): Long {
        val connection = (URL("$PROJECT_URL/rest/v1/rpc/register_app_install").openConnection() as HttpURLConnection)
        try {
            connection.requestMethod = "POST"
            connection.connectTimeout = 12_000
            connection.readTimeout = 12_000
            connection.doOutput = true
            connection.setRequestProperty("apikey", PUBLISHABLE_KEY)
            connection.setRequestProperty("Authorization", "Bearer $PUBLISHABLE_KEY")
            connection.setRequestProperty("Content-Type", "application/json")
            connection.setRequestProperty("Accept", "application/json")
            val body = JSONObject().put("p_install_id", installId).toString()
            connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val response = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (status !in 200..299) {
                throw IllegalStateException("Supabase request failed: HTTP $status")
            }
            return response.trim().toLongOrNull()
                ?: throw IllegalStateException("Supabase returned an invalid user count")
        } finally {
            connection.disconnect()
        }
    }
}
