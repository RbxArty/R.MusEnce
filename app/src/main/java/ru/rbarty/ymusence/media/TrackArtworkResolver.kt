package ru.rbarty.ymusence.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.security.MessageDigest

/**
 * Resolves artwork without scraping player apps. Embedded MediaSession art and
 * provider artwork URIs are preferred; iTunes Search is a metadata-checked fallback.
 * Results are stored on-device so they remain available offline.
 */
internal object TrackArtworkResolver {
    private const val MAX_IMAGE_BYTES = 6 * 1024 * 1024
    private const val MAX_DIMENSION = 512

    fun resolve(
        context: Context,
        title: String,
        artist: String,
        album: String?,
        artworkUri: String?,
        destination: File
    ): Bitmap? {
        val cleanedTitle = clean(title)
        val parts = cleanedTitle.split(" - ", limit = 2)
        val safeTitle = if (parts.size == 2) parts[1].trim() else cleanedTitle
        val safeArtist = if (parts.size == 2) parts[0].trim() else clean(artist)
        if (safeTitle.isBlank() || safeArtist.isBlank()) return null

        if (!destination.isFile && !artworkUri.isNullOrBlank()) {
            downloadImage(artworkUri, destination)?.let { return it }
        }
        if (destination.isFile) decode(destination)?.let { return it }

        val query = listOf(safeTitle, safeArtist)
            .joinToString(" ")
        val encoded = URLEncoder.encode(query, StandardCharsets.UTF_8.name())
        val endpoint = "https://itunes.apple.com/search?term=$encoded&entity=song&limit=15"
        val response = readHttps(endpoint, 1_000_000) ?: return null
        val results = runCatching { JSONObject(response).optJSONArray("results") }.getOrNull()
            ?: return null

        val wantedTitle = normalize(safeTitle)
        val wantedArtist = normalize(safeArtist)
        val wantedAlbum = normalize(album.orEmpty())
        var bestUrl: String? = null
        var bestScore = 0
        for (index in 0 until results.length()) {
            val item = results.optJSONObject(index) ?: continue
            val candidateTitle = normalize(item.optString("trackName"))
            val candidateArtist = normalize(item.optString("artistName"))
            val candidateAlbum = normalize(item.optString("collectionName"))
            if (candidateTitle != wantedTitle || candidateArtist.isBlank()) continue
            if (candidateArtist != wantedArtist &&
                !wantedArtist.contains(candidateArtist) &&
                !candidateArtist.contains(wantedArtist)) continue
            val score = (if (candidateArtist == wantedArtist) 8 else 4) + if (wantedAlbum.isNotBlank() && candidateAlbum == wantedAlbum) 2 else 0
            if (score > bestScore) {
                bestScore = score
                bestUrl = item.optString("artworkUrl600")
                    .ifBlank { item.optString("artworkUrl100") }
                    
            }
        }
        val url = bestUrl ?: return null
        return downloadImage(url.replace("100x100bb", "600x600bb"), destination)
            ?: downloadImage(url, destination)
    }

    private fun clean(value: String): String = value
        .replace('_', ' ')
        .replace(Regex("(?i)\\s*\\(\\s*[a-z0-9-]+\\.[a-z]{2,}\\s*\\)\\s*$"), "")
        .replace(Regex("(?i)\\.(mp3|flac|m4a|wav|ogg)$"), "")
        .replace(Regex("\\s+"), " ")
        .trim()

    private fun normalize(value: String): String = value.lowercase()
        .replace(Regex("[^\\p{L}\\p{N}]"), "")

    private fun readHttps(address: String, maxBytes: Int): String? {
        val connection = runCatching { URL(address).openConnection() as? HttpURLConnection }.getOrNull()
            ?: return null
        return try {
            connection.connectTimeout = 5_000
            connection.readTimeout = 7_000
            connection.instanceFollowRedirects = true
            connection.setRequestProperty("User-Agent", "R.MusEnce/1.0 (Android)")
            if (connection.url.protocol != "https") return null
            val bytes = connection.inputStream.use { input ->
                val output = ByteArrayOutputStream()
                val buffer = ByteArray(16 * 1024)
                var total = 0
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    total += count
                    if (total > maxBytes) return null
                    output.write(buffer, 0, count)
                }
                output.toByteArray()
            }
            bytes.toString(StandardCharsets.UTF_8)
        } catch (_: Exception) {
            null
        } finally {
            connection.disconnect()
        }
    }

    private fun downloadImage(address: String, destination: File): Bitmap? {
        val uri = runCatching { Uri.parse(address) }.getOrNull() ?: return null
        if (uri.scheme != "https") return null
        val connection = runCatching { URL(address).openConnection() as? HttpURLConnection }.getOrNull()
            ?: return null
        return try {
            connection.connectTimeout = 5_000
            connection.readTimeout = 7_000
            connection.instanceFollowRedirects = true
            connection.setRequestProperty("User-Agent", "R.MusEnce/1.0 (Android)")
            if (connection.url.protocol != "https") return null
            val bytes = connection.inputStream.use { input ->
                val output = ByteArrayOutputStream()
                val buffer = ByteArray(16 * 1024)
                var total = 0
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    total += count
                    if (total > MAX_IMAGE_BYTES) return null
                    output.write(buffer, 0, count)
                }
                output.toByteArray()
            }
            val bitmap = decodeSampled(bytes) ?: return null
            destination.parentFile?.mkdirs()
            destination.outputStream().use { output ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 90, output)
            }
            bitmap
        } catch (_: Exception) {
            null
        } finally {
            connection.disconnect()
        }
    }

    private fun decode(file: File): Bitmap? = runCatching {
        decodeSampled(file.readBytes())
    }.getOrNull()

    private fun decodeSampled(bytes: ByteArray): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (maxOf(bounds.outWidth / sample, bounds.outHeight / sample) > MAX_DIMENSION * 2) {
            sample *= 2
        }
        return BitmapFactory.decodeByteArray(
            bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample }
        )
    }

    fun cacheFile(context: Context, packageName: String, title: String, artist: String): File {
        val key = "$packageName|$title|$artist"
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(key.toByteArray(StandardCharsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        return File(File(context.filesDir, "track_artwork"), "$digest.jpg")
    }
}
