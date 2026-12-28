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
        val safeTitle = TrackMetadataSanitizer.cleanTitle(
            if (parts.size == 2) parts[1].trim() else cleanedTitle
        )
        val safeArtist = TrackMetadataSanitizer.cleanArtist(
            if (parts.size == 2) parts[0].trim() else clean(artist)
        )
        if (safeTitle.isBlank()) return null

        val cachedBitmap = if (destination.isFile) decode(destination) else null
        val cachedUrl = cachedArtworkUrl(destination)
        if (cachedBitmap != null && !cachedUrl.isNullOrBlank()) return cachedBitmap

        // Prefer the provider's own public URL, but still search for a shareable
        // URL when Android supplied only a local bitmap or a non-public URI.
        if (!artworkUri.isNullOrBlank()) {
            downloadImage(artworkUri, destination)?.let { return it }
        }

        val query = listOf(safeTitle, safeArtist)
            .joinToString(" ")
        val encoded = URLEncoder.encode(query, StandardCharsets.UTF_8.name())
        val endpoint = "https://itunes.apple.com/search?term=$encoded&entity=song&limit=15"
        val response = readHttps(endpoint, 1_000_000)
            ?: return resolveDeezer(safeTitle, safeArtist, destination) ?: cachedBitmap
        val results = runCatching { JSONObject(response).optJSONArray("results") }.getOrNull()
            ?: return resolveDeezer(safeTitle, safeArtist, destination) ?: cachedBitmap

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
        val url = bestUrl?.takeIf { it.isNotBlank() }
            ?: return resolveDeezer(safeTitle, safeArtist, destination) ?: cachedBitmap
        return downloadImage(url.replace("100x100bb", "600x600bb"), destination)
            ?: downloadImage(url, destination)
            ?: resolveDeezer(safeTitle, safeArtist, destination)
            ?: cachedBitmap
    }

    private fun resolveDeezer(title: String, artist: String, destination: File): Bitmap? {
        val query = URLEncoder.encode("$title $artist", StandardCharsets.UTF_8.name())
        val response = readHttps("https://api.deezer.com/search?q=$query&limit=25", 1_000_000) ?: return null
        val results = runCatching { JSONObject(response).optJSONArray("data") }.getOrNull() ?: return null
        val wantedTitle = normalize(title)
        val wantedArtist = normalize(artist)
        for (index in 0 until results.length()) {
            val item = results.optJSONObject(index) ?: continue
            if (normalize(item.optString("title")) != wantedTitle &&
                normalize(item.optString("title_short")) != wantedTitle) continue
            val performer = item.optJSONObject("artist") ?: continue
            val candidate = normalize(performer.optString("name"))
            if (candidate.isBlank()) continue
            if (wantedArtist.isNotBlank() &&
                !(wantedArtist.contains(candidate) || candidate.contains(wantedArtist))
            ) continue
            val album = item.optJSONObject("album") ?: continue
            for (key in listOf("cover_xl", "cover_big", "cover_medium")) {
                downloadImage(album.optString(key), destination)?.let { return it }
            }
            downloadImage(performer.optString("picture_xl"), destination)?.let { return it }
        }
        return null
    }

    private fun clean(value: String): String = TrackMetadataSanitizer.cleanTitle(
        value.replace('_', ' ')
            .replace(Regex("(?i)\\.(mp3|flac|m4a|wav|ogg)$"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
    )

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
                    if (count == 0) {
                        val singleByte = input.read()
                        if (singleByte < 0) break
                        total++
                        if (total > maxBytes) return null
                        output.write(singleByte)
                        continue
                    }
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

    fun cachedArtworkUrl(destination: File): String? = runCatching {
        File(destination.path + ".url").readText().trim().takeIf { it.startsWith("https://") }
    }.getOrNull()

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
                    if (count == 0) {
                        val singleByte = input.read()
                        if (singleByte < 0) break
                        total++
                        if (total > MAX_IMAGE_BYTES) return null
                        output.write(singleByte)
                        continue
                    }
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
            runCatching { File(destination.path + ".url").writeText(address) }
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
