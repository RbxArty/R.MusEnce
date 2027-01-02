package ru.rbarty.ymusence.media

import ru.rbarty.ymusence.ui.AccentText
import ru.rbarty.ymusence.ui.Deep
import ru.rbarty.ymusence.ui.Foreground
import ru.rbarty.ymusence.ui.Glass
import ru.rbarty.ymusence.ui.Muted
import ru.rbarty.ymusence.ui.standardThemeOutline
import ru.rbarty.ymusence.ui.surfaceGradient

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import ru.rbarty.ymusence.shared.SupabaseAccountClient
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import java.text.Collator
import java.util.Locale

private const val LIBRARY_PREFS = "personal_media_library"
private const val LIBRARY_ITEMS_KEY = "items"
private const val LIBRARY_DELETED_KEY = "deleted_ids"
private const val MAX_TRACK_BYTES = 50L * 1024L * 1024L

internal fun cleanOptionalTrackMetadata(value: String?): String? =
    value?.let(TrackMetadataSanitizer::cleanOptional)?.takeIf(String::isNotEmpty)

internal data class PersonalLibraryTrack(
    val id: String,
    val title: String,
    val artist: String,
    val album: String?,
    val mimeType: String,
    val localFileName: String,
    val storagePath: String = "",
    val addedAt: Long = System.currentTimeMillis(),
    val streamUrl: String? = null,
    val artworkUrl: String? = null
)

internal fun audiusLibraryTrackId(streamUrl: String): String? {
    if (!streamUrl.startsWith("https://api.audius.co/v1/tracks/")) return null
    val remoteId = streamUrl.substringAfter("/tracks/", "").substringBefore("/stream")
    if (remoteId.isBlank() || !remoteId.all { it.isLetterOrDigit() || it == '-' || it == '_' }) return null
    return "audius-$remoteId"
}

internal object PersonalMediaLibraryStore {

    fun addOnline(
        context: Context,
        title: String,
        artist: String,
        streamUrl: String,
        artworkUrl: String?,
        addedAt: Long? = null,
        preserveExistingAddedAt: Boolean = false
    ): PersonalLibraryTrack {
        require(streamUrl.startsWith("https://api.audius.co/v1/tracks/")) {
            "Invalid music stream URL"
        }
        val id = audiusLibraryTrackId(streamUrl)
            ?: error("Invalid online track ID")
        val artworkFile = File(directory(context), "$id.jpg")
        if (!artworkUrl.isNullOrBlank() && artworkUrl.startsWith("https://")) {
            runCatching {
                val connection = java.net.URL(artworkUrl).openConnection() as java.net.HttpURLConnection
                connection.connectTimeout = 7000
                connection.readTimeout = 7000
                connection.instanceFollowRedirects = true
                try {
                    require(connection.responseCode == 200)
                    val bytes = connection.inputStream.use { it.readBytes() }
                    require(bytes.size <= 5 * 1024 * 1024)
                    FileOutputStream(artworkFile).use { it.write(bytes) }
                } finally {
                    connection.disconnect()
                }
            }
        }
        val existing = load(context).firstOrNull { it.id == id }
        val track = PersonalLibraryTrack(
            id = id,
            title = TrackMetadataSanitizer.cleanTitle(title),
            artist = TrackMetadataSanitizer.cleanArtist(artist),
            album = null,
            mimeType = "audio/mpeg",
            localFileName = "",
            addedAt = addedAt?.takeIf { it > 0L }
                ?: if (preserveExistingAddedAt) existing?.addedAt ?: System.currentTimeMillis()
                else System.currentTimeMillis(),
            streamUrl = streamUrl,
            artworkUrl = artworkUrl
        )
        save(context, load(context).filterNot { it.id == id } + track)
        clearDeleted(context, id)
        return track
    }

    private fun prefs(context: Context) =
        context.getSharedPreferences(LIBRARY_PREFS, Context.MODE_PRIVATE)

    fun directory(context: Context): File =
        File(context.filesDir, "personal_media_library").apply { mkdirs() }

    fun load(context: Context): List<PersonalLibraryTrack> {
        val array = runCatching {
            JSONArray(prefs(context).getString(LIBRARY_ITEMS_KEY, "[]"))
        }.getOrElse { JSONArray() }
        return (0 until array.length()).mapNotNull { index ->
            runCatching {
                val item = array.getJSONObject(index)
                val id = item.getString("id")
                val localFileName = item.optString("localFileName")
                val streamUrl = item.optString("streamUrl").takeIf { it.startsWith("https://api.audius.co/v1/tracks/") }
                require(
                    id.matches(Regex("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}")) ||
                        (id.startsWith("audius-") && id.removePrefix("audius-").all { it.isLetterOrDigit() || it == '-' || it == '_' })
                )
                if (streamUrl == null) {
                    require(localFileName.isNotBlank() && localFileName != "." && localFileName != "..")
                    require('/' !in localFileName && '\\' !in localFileName)
                }
                PersonalLibraryTrack(
                    id = id,
                    title = TrackMetadataSanitizer.cleanTitle(item.optString("title")).ifBlank { context.getString(ru.rbarty.ymusence.R.string.unknown_track) },
                    artist = TrackMetadataSanitizer.cleanArtist(item.optString("artist")),
                    album = TrackMetadataSanitizer.cleanOptional(item.optString("album")).ifBlank { null },
                    mimeType = item.optString("mimeType", "application/octet-stream"),
                    localFileName = localFileName,
                    storagePath = item.optString("storagePath"),
                    addedAt = item.optLong("addedAt", File(directory(context), localFileName).lastModified().takeIf { it > 0L } ?: System.currentTimeMillis()),
                    streamUrl = streamUrl,
                    artworkUrl = item.optString("artworkUrl").takeIf { it.startsWith("https://") }
                )
            }.getOrNull()
        }.filter { track ->
            track.streamUrl?.startsWith("https://api.audius.co/v1/tracks/") == true ||
                (track.localFileName.isNotBlank() && File(directory(context), track.localFileName).let { it.isFile && it.length() > 0L })
        }
    }

    fun save(context: Context, tracks: List<PersonalLibraryTrack>) {
        val array = JSONArray()
        tracks.forEach { track ->
            array.put(JSONObject().apply {
                put("id", track.id)
                put("title", track.title)
                put("artist", track.artist)
                put("album", track.album ?: JSONObject.NULL)
                put("mimeType", track.mimeType)
                put("localFileName", track.localFileName)
                put("storagePath", track.storagePath)
                put("addedAt", track.addedAt)
                put("streamUrl", track.streamUrl ?: JSONObject.NULL)
                put("artworkUrl", track.artworkUrl ?: JSONObject.NULL)
            })
        }
        prefs(context).edit().putString(LIBRARY_ITEMS_KEY, array.toString()).apply()
    }

    fun deletedIds(context: Context): Set<String> =
        prefs(context).getStringSet(LIBRARY_DELETED_KEY, emptySet())?.toSet().orEmpty()

    fun markDeleted(context: Context, id: String) {
        val updated = deletedIds(context) + id
        prefs(context).edit().putStringSet(LIBRARY_DELETED_KEY, updated).apply()
    }

    fun clearDeleted(context: Context, id: String) {
        val updated = deletedIds(context) - id
        prefs(context).edit().putStringSet(LIBRARY_DELETED_KEY, updated).apply()
    }

    private fun cleanTrackName(value: String): String = TrackMetadataSanitizer.cleanTitle(
        value.replace(Regex("(?i)\\.(mp3|flac|m4a|wav|ogg|opus|aac|wma|webm)$"), "")
            .replace('_', ' ')
    )

    private fun parseTrackName(context: Context, title: String, artist: String, filename: String): Pair<String, String> {
        val cleanTitle = cleanTrackName(title)
        val cleanArtist = cleanTrackName(artist)
        val cleanFile = cleanTrackName(filename)
        val parts = cleanTitle.ifBlank { cleanFile }.split(Regex("\\s+[-–—]\\s+"), limit = 2)
        val fileParts = cleanFile.split(Regex("\\s+[-–—]\\s+"), limit = 2)
        val parsedTitle = if (parts.size == 2 && cleanArtist.isBlank()) parts[1] else cleanTitle.ifBlank {
            if (fileParts.size == 2) fileParts[1] else cleanFile
        }
        val parsedArtist = cleanArtist.ifBlank {
            when {
                parts.size == 2 -> parts[0]
                fileParts.size == 2 -> fileParts[0]
                else -> ""
            }
        }
        return parsedTitle.ifBlank { context.getString(ru.rbarty.ymusence.R.string.unknown_track) } to parsedArtist
    }

    class DuplicateAudioException : IllegalArgumentException()

    private fun audioHash(file: File): ByteArray {
        val digest = java.security.MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(65536)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest()
    }

    fun import(context: Context, uri: Uri, pending: List<PersonalLibraryTrack> = emptyList()): PersonalLibraryTrack {
        val resolver = context.contentResolver
        val displayName = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }?.takeIf { it.isNotBlank() } ?: context.getString(ru.rbarty.ymusence.R.string.library_audio_file)
        val id = UUID.randomUUID().toString()
        val extension = displayName.substringAfterLast('.', "audio").lowercase()
            .filter { it.isLetterOrDigit() }.take(8).ifBlank { "audio" }
        val localName = "$id.$extension"
        val target = File(directory(context), localName)
        val artworkFile = File(directory(context), "$id.jpg")
        try {
            val input = resolver.openInputStream(uri)
                ?: error(context.getString(ru.rbarty.ymusence.R.string.library_open_audio_failed))
            input.use { source ->
                FileOutputStream(target).use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var total = 0L
                    while (true) {
                        val count = source.read(buffer)
                        if (count < 0) break
                        if (count == 0) {
                            // Be defensive with provider streams that transiently return zero.
                            val singleByte = source.read()
                            if (singleByte < 0) break
                            total++
                            require(total <= MAX_TRACK_BYTES) {
                                context.getString(ru.rbarty.ymusence.R.string.library_audio_size_limit)
                            }
                            output.write(singleByte)
                            continue
                        }
                        total += count
                        require(total <= MAX_TRACK_BYTES) {
                            context.getString(ru.rbarty.ymusence.R.string.library_audio_size_limit)
                        }
                        output.write(buffer, 0, count)
                    }
                    output.fd.sync()
                }
            }
            require(target.length() > 0L) {
                context.getString(ru.rbarty.ymusence.R.string.library_open_audio_failed)
            }
            val hash = audioHash(target)
            if ((load(context) + pending).any { track ->
                    track.streamUrl == null && File(directory(context), track.localFileName).let { existing ->
                        existing.isFile && existing.length() == target.length() && audioHash(existing).contentEquals(hash)
                    }
                }) throw DuplicateAudioException()
            val retriever = MediaMetadataRetriever()
            val metadata = try {
                runCatching {
                    retriever.setDataSource(context, Uri.fromFile(target))
                    retriever.embeddedPicture?.let { art ->
                        FileOutputStream(artworkFile).use { it.write(art) }
                    }
                    Triple(
                        retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE),
                        retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST),
                        retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)
                    )
                }.getOrNull()
            } finally {
                runCatching { retriever.release() }
            }
            val (resolvedTitle, resolvedArtist) = parseTrackName(
                context, metadata?.first.orEmpty(), metadata?.second.orEmpty(), displayName
            )
            val resolvedAlbum = cleanOptionalTrackMetadata(metadata?.third)
            if (resolvedArtist.isNotBlank()) {
                runCatching {
                    TrackArtworkResolver.resolve(
                        context,
                        resolvedTitle,
                        resolvedArtist,
                        resolvedAlbum,
                        null,
                        artworkFile
                    )
                }
            }
            val rawMime = resolver.getType(uri)?.lowercase()
            val mime = rawMime?.takeIf {
                it in setOf("audio/mpeg", "audio/mp4", "audio/aac", "audio/flac", "audio/wav",
                    "audio/x-wav", "audio/ogg", "audio/opus", "audio/webm", "audio/3gpp", "audio/amr")
            } ?: "application/octet-stream"
            return PersonalLibraryTrack(
                id = id,
                title = TrackMetadataSanitizer.cleanTitle(resolvedTitle)
                    .ifBlank { context.getString(ru.rbarty.ymusence.R.string.unknown_track) },
                artist = TrackMetadataSanitizer.cleanArtist(resolvedArtist),
                album = resolvedAlbum,
                mimeType = mime,
                localFileName = localName
            )
        } catch (error: Exception) {
            // A failed import must never leave a partial/orphaned media file behind.
            target.delete()
            artworkFile.delete()
            throw error
        }
    }

    /** Removes files from a batch that was not committed to the library index. */
    fun discardUncommittedImport(context: Context, track: PersonalLibraryTrack) {
        File(directory(context), track.localFileName).delete()
        File(directory(context), "${track.id}.jpg").delete()
    }

    fun remove(context: Context, track: PersonalLibraryTrack) {
        // Persist the tombstone first so an interrupted local delete cannot resurrect remotely.
        markDeleted(context, track.id)
        purge(context, track)
    }

    /** Removes a cloud-deleted copy locally without creating a new deletion request. */
    fun purge(context: Context, track: PersonalLibraryTrack) {
        File(directory(context), track.localFileName).delete()
        File(directory(context), "${track.id}.jpg").delete()
        save(context, load(context).filterNot { it.id == track.id })
    }

    fun loadArtwork(context: Context, track: PersonalLibraryTrack): Bitmap? =
        BitmapFactory.decodeFile(File(directory(context), "${track.id}.jpg").absolutePath)

    fun storeDownloaded(context: Context, track: SupabaseAccountClient.CloudLibraryTrack, bytes: ByteArray) {
        require(track.id.matches(Regex("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}")))
        require(bytes.isNotEmpty() && bytes.size.toLong() <= MAX_TRACK_BYTES)
        val extension = MimeTypeMap.getSingleton().getExtensionFromMimeType(track.mimeType) ?: "audio"
        val fileName = "${track.id}.$extension"
        val audioFile = File(directory(context), fileName)
        try {
            FileOutputStream(audioFile).use { output ->
                output.write(bytes)
                output.fd.sync()
            }
        } catch (error: Exception) {
            audioFile.delete()
            throw error
        }
        val retriever = MediaMetadataRetriever()
        runCatching {
            retriever.setDataSource(audioFile.absolutePath)
            retriever.embeddedPicture?.let { art ->
                FileOutputStream(File(directory(context), "${track.id}.jpg")).use { it.write(art) }
            }
        }
        runCatching { retriever.release() }
        if (!File(directory(context), "${track.id}.jpg").isFile && track.artist.isNotBlank()) {
            runCatching {
                TrackArtworkResolver.resolve(
                    context, track.title, track.artist, track.album, null,
                    File(directory(context), "${track.id}.jpg")
                )
            }
        }
        val existing = load(context).filterNot { it.id == track.id }
        save(context, existing + PersonalLibraryTrack(
            track.id, TrackMetadataSanitizer.cleanTitle(track.title).ifBlank { context.getString(ru.rbarty.ymusence.R.string.unknown_track) },
            TrackMetadataSanitizer.cleanArtist(track.artist.orEmpty()), TrackMetadataSanitizer.cleanOptional(track.album.orEmpty()),
            track.mimeType, fileName, track.storagePath
        ))
    }
}

private val personalLibrarySyncMutex = Mutex()

internal suspend fun syncPersonalMediaLibrary(
    context: Context,
    client: SupabaseAccountClient,
    session: SupabaseAccountClient.AccountSession
) = personalLibrarySyncMutex.withLock {
    withContext(Dispatchers.IO) {
    var local = PersonalMediaLibraryStore.load(context)
    val cloud = client.loadPersonalLibrary(session)
    val cloudStreams = client.loadPersonalLibraryStreams(session)
    val deleted = PersonalMediaLibraryStore.deletedIds(context)

    // Streamed catalogue items have metadata and an Audius URL, not a local audio
    // file. Synchronize those separately so they follow the account on every device.
    deleted.filter { it.startsWith("audius-") }.forEach { id ->
        val remote = cloudStreams.firstOrNull { it.trackId == id }
        if (remote != null && remote.deletedAt.isNullOrBlank()) {
            client.deletePersonalLibraryStream(session, id)
        }
        // The remote delete either just completed or its tombstone already exists.
        PersonalMediaLibraryStore.clearDeleted(context, id)
    }
    val remotelyDeletedStreamIds = cloudStreams.filter { !it.deletedAt.isNullOrBlank() }
        .associateBy { it.trackId }
    val readdedLocalStreamIds = mutableSetOf<String>()
    local.filter { it.streamUrl != null && it.id !in deleted }.forEach { item ->
        val remoteTombstone = remotelyDeletedStreamIds[item.id] ?: return@forEach
        val deletedAtMs = runCatching {
            java.time.Instant.parse(remoteTombstone.deletedAt).toEpochMilli()
        }.getOrDefault(Long.MAX_VALUE)
        if (item.addedAt > deletedAtMs) {
            // A newer local add is an intentional re-add, not an old copy to purge.
            client.savePersonalLibraryStream(
                session,
                SupabaseAccountClient.CloudLibraryStreamTrack(
                    trackId = item.id,
                    title = item.title,
                    artist = item.artist,
                    streamUrl = item.streamUrl.orEmpty(),
                    artworkUrl = item.artworkUrl,
                    addedAt = java.time.Instant.ofEpochMilli(item.addedAt).toString(),
                    updatedAt = ""
                )
            )
            readdedLocalStreamIds += item.id
        } else {
            PersonalMediaLibraryStore.purge(context, item)
        }
    }
    val deletedStreamIds = remotelyDeletedStreamIds.keys - readdedLocalStreamIds
    val activeCloudStreams = cloudStreams.filter {
        it.deletedAt.isNullOrBlank() && it.trackId !in deleted
    }
    local = PersonalMediaLibraryStore.load(context)
    local.filter {
        it.streamUrl != null && it.id !in deleted &&
            it.id !in deletedStreamIds && it.id !in readdedLocalStreamIds
    }.forEach { item ->
            val remote = activeCloudStreams.firstOrNull { it.trackId == item.id }
            if (remote == null) {
                client.savePersonalLibraryStream(
                    session,
                    SupabaseAccountClient.CloudLibraryStreamTrack(
                        trackId = item.id,
                        title = item.title,
                        artist = item.artist,
                        streamUrl = item.streamUrl.orEmpty(),
                        artworkUrl = item.artworkUrl,
                        addedAt = java.time.Instant.ofEpochMilli(item.addedAt).toString(),
                        updatedAt = ""
                    )
                )
            } else {
                val remoteAddedAt = runCatching {
                    java.time.Instant.parse(remote.addedAt).toEpochMilli()
                }.getOrNull()
                when {
                    remote.streamUrl != item.streamUrl ||
                        remote.title != item.title ||
                        remote.artist != item.artist ||
                        remote.artworkUrl != item.artworkUrl ||
                        (remoteAddedAt != null && item.addedAt < remoteAddedAt) -> {
                        PersonalMediaLibraryStore.addOnline(
                            context, remote.title, remote.artist, remote.streamUrl, remote.artworkUrl,
                            addedAt = remoteAddedAt,
                            preserveExistingAddedAt = true
                        )
                    }
                    remoteAddedAt != null && item.addedAt > remoteAddedAt -> {
                        client.savePersonalLibraryStream(
                            session,
                            SupabaseAccountClient.CloudLibraryStreamTrack(
                                trackId = item.id,
                                title = item.title,
                                artist = item.artist,
                                streamUrl = item.streamUrl.orEmpty(),
                                artworkUrl = item.artworkUrl,
                                addedAt = java.time.Instant.ofEpochMilli(item.addedAt).toString(),
                                updatedAt = ""
                            )
                        )
                    }
                }
            }
        }
    local = PersonalMediaLibraryStore.load(context)
    activeCloudStreams.filterNot { remote -> local.any { it.id == remote.trackId } }
        .forEach { remote ->
            PersonalMediaLibraryStore.addOnline(
                context, remote.title, remote.artist, remote.streamUrl, remote.artworkUrl,
                addedAt = runCatching { java.time.Instant.parse(remote.addedAt).toEpochMilli() }.getOrNull(),
                preserveExistingAddedAt = true
            )
        }
    local = PersonalMediaLibraryStore.load(context)

    cloud.filter { it.id in deleted }.forEach { remote ->
        client.deletePersonalLibraryTrack(session, remote.id, remote.storagePath)
        PersonalMediaLibraryStore.clearDeleted(context, remote.id)
    }
    // A locally removed track that never reached the cloud needs no tombstone.
    deleted.filterNot { it.startsWith("audius-") }
        .filter { id -> cloud.none { it.id == id } }
        .forEach { PersonalMediaLibraryStore.clearDeleted(context, it) }

    val remotelyDeletedIds = cloud.filter { !it.deletedAt.isNullOrBlank() }
        .map { it.id }.toSet()
    local.filter { it.id in remotelyDeletedIds }.forEach {
        PersonalMediaLibraryStore.purge(context, it)
    }

    val activeCloud = cloud.filter { it.deletedAt.isNullOrBlank() && it.id !in deleted }
    val cloudById = activeCloud.associateBy { it.id }
    local = local.filterNot { it.id in deleted || it.id in remotelyDeletedIds }.map { item ->
        val remote = cloudById[item.id]
        if (remote != null) item.copy(
            title = TrackMetadataSanitizer.cleanTitle(remote.title).ifBlank { context.getString(ru.rbarty.ymusence.R.string.unknown_track) },
            artist = TrackMetadataSanitizer.cleanArtist(remote.artist),
            album = TrackMetadataSanitizer.cleanOptional(remote.album.orEmpty()),
            mimeType = remote.mimeType,
            storagePath = remote.storagePath
        ) else item
    }
    val localIds = local.map { it.id }.toSet()
    activeCloud.filterNot { it.id in localIds }.forEach { remote ->
        require(remote.id.matches(Regex("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}")))
        require(remote.storagePath.startsWith(session.userId + "/") && !remote.storagePath.contains(".."))
        val bytes = client.downloadPersonalLibraryFile(session, remote.storagePath)
        require(bytes.isNotEmpty() && bytes.size.toLong() <= MAX_TRACK_BYTES) { context.getString(ru.rbarty.ymusence.R.string.library_cloud_audio_size_limit) }
        PersonalMediaLibraryStore.storeDownloaded(context, remote, bytes)
    }
    // Include tracks restored from cloud before persisting the merged library.
    local = PersonalMediaLibraryStore.load(context)
    val knownCloudIds = cloud.map { it.id }.toSet()
    // Streaming catalogue entries have no local audio file; their account metadata
    // was synchronized in the separate stream table above and they skip file upload.
    local.filter { it.streamUrl == null && it.id !in knownCloudIds }.forEach { item ->
        val file = File(PersonalMediaLibraryStore.directory(context), item.localFileName)
        // A file can disappear between library loading and this sync pass (user deletion,
        // storage cleanup, or another device-local operation). Skip it rather than aborting
        // synchronization of every other track.
        if (!file.isFile || file.length() <= 0L) return@forEach
        require(file.length() <= MAX_TRACK_BYTES) { context.getString(ru.rbarty.ymusence.R.string.library_audio_size_limit) }
        val extension = item.localFileName.substringAfterLast('.', "audio")
        val storagePath = "${session.userId}/${item.id}.$extension"
        client.uploadPersonalLibraryFile(session, storagePath, file.readBytes(), item.mimeType)
        client.savePersonalLibraryTrack(
            session,
            SupabaseAccountClient.CloudLibraryTrack(
                item.id, item.title, item.artist, item.album, item.mimeType, storagePath, ""
            )
        )
        local = local.map { if (it.id == item.id) it.copy(storagePath = storagePath) else it }
    }
    PersonalMediaLibraryStore.save(context, local)
    PersonalMediaLibraryStore.load(context)
    }
}

private enum class LibrarySortMode(val label: Int) {
    ADDED(ru.rbarty.ymusence.R.string.ui_sort_added),
    TITLE(ru.rbarty.ymusence.R.string.ui_sort_title),
    FREQUENCY(ru.rbarty.ymusence.R.string.ui_sort_frequency),
    RECENT(ru.rbarty.ymusence.R.string.ui_sort_recent)
}

internal fun libraryTitleSortGroup(title: String): Int {
    val first = title.trim().firstOrNull() ?: return 0
    return when {
        first in 'А'..'Я' || first in 'а'..'я' || first == 'Ё' || first == 'ё' -> 1
        first.isLetter() -> 2
        else -> 0
    }
}

private fun libraryTrackKey(track: PersonalLibraryTrack): String =
    "${track.artist.trim().lowercase(Locale.ROOT).ifBlank { "unknown artist" }}|${track.title.trim().lowercase(Locale.ROOT).replace(Regex("\\s+"), " ")}"

internal fun sortPersonalLibraryTracks(
    tracks: List<PersonalLibraryTrack>,
    mode: String,
    stats: Map<String, LibraryListeningStat>
): List<PersonalLibraryTrack> {
    return when (mode) {
        "TITLE" -> {
            val russian = Collator.getInstance(Locale("ru")).apply { strength = Collator.PRIMARY }
            val english = Collator.getInstance(Locale.ENGLISH).apply { strength = Collator.PRIMARY }
            // Requested order: numeric/symbol-prefixed titles first,
            // then the exact Russian alphabet, then all other letters.
            tracks.sortedWith { a, b ->
                val ga = libraryTitleSortGroup(a.title)
                val gb = libraryTitleSortGroup(b.title)
                if (ga != gb) ga.compareTo(gb) else {
                    val collator = if (ga == 1) russian else english
                    collator.compare(a.title.trim(), b.title.trim())
                }
            }
        }
        "FREQUENCY" -> tracks.sortedWith(
            compareByDescending<PersonalLibraryTrack> { stats[libraryTrackKey(it)]?.plays ?: 0 }
                .thenBy { it.title.lowercase(Locale.ROOT) }
        )
        "RECENT" -> tracks.sortedWith(
            compareByDescending<PersonalLibraryTrack> { stats[libraryTrackKey(it)]?.lastPlayedAt ?: 0L }
                .thenBy { it.title.lowercase(Locale.ROOT) }
        )
        else -> tracks.sortedByDescending { it.addedAt }
    }
}

private fun normalizeLibrarySearchText(value: String): String =
    value.lowercase(java.util.Locale.ROOT)
        .replace('ё', 'е')
        .replace(Regex("[^\\p{L}\\p{N}]+"), " ")
        .trim()
        .replace(Regex("\\s+"), " ")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PersonalMediaLibraryScreen(
    accountSession: SupabaseAccountClient.AccountSession?,
    accountClient: SupabaseAccountClient,
    onMessage: (String) -> Unit,
    onPlay: (PersonalLibraryTrack) -> Unit,
    onSearch: () -> Unit = {}
) {
    val context = LocalContext.current
    val syncNowDescription = androidx.compose.ui.res.stringResource(ru.rbarty.ymusence.R.string.library_sync_now)
    val playTrackDescription = androidx.compose.ui.res.stringResource(ru.rbarty.ymusence.R.string.library_play_track)
    val removeTrackDescription = androidx.compose.ui.res.stringResource(ru.rbarty.ymusence.R.string.library_remove_track)
    val scope = rememberCoroutineScope()
    val tracks = remember { mutableStateListOf<PersonalLibraryTrack>().apply { addAll(PersonalMediaLibraryStore.load(context)) } }
    var busy by remember { mutableStateOf(false) }
    var sortSheetVisible by remember { mutableStateOf(false) }
    var sortMode by remember { mutableStateOf("ADDED") }
    var searchQuery by remember { mutableStateOf("") }
    val listeningStats by ListeningStatsStore.snapshot.collectAsState()
    val trackStats = remember(listeningStats) { ListeningStatsStore.libraryTrackStats() }
    val sortedTracks = remember(tracks.toList(), sortMode, trackStats) {
        sortPersonalLibraryTracks(tracks.toList(), sortMode, trackStats)
    }
    val filteredTracks = remember(sortedTracks, searchQuery) {
        val query = normalizeLibrarySearchText(searchQuery)
        if (query.isBlank()) sortedTracks
        else {
            val queryTokens = query.split(' ').filter { it.isNotBlank() }
            sortedTracks.filter { track ->
                val metadata = normalizeLibrarySearchText(
                    listOf(track.title, track.artist, track.album.orEmpty()).joinToString(" ")
                )
                val metadataTokens = metadata.split(' ').toSet()
                // Match every query word across title, artist and album, regardless
                // of their order. This supports "artist — track" and Russian ё/e.
                queryTokens.all { token ->
                    token in metadataTokens || metadataTokens.any { it.startsWith(token) }
                }
            }
        }
    }
    var deletingTrackIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) {
            scope.launch {
                busy = true
                try {
                    val existingTracks = tracks.toList()
                    var duplicates = 0
                    val imported = withContext(Dispatchers.IO) {
                        val batch = mutableListOf<PersonalLibraryTrack>()
                        try {
                            uris.forEach { uri ->
                                try {
                                    batch += PersonalMediaLibraryStore.import(context, uri, batch)
                                } catch (_: PersonalMediaLibraryStore.DuplicateAudioException) {
                                    duplicates++
                                }
                            }
                            batch
                        } catch (error: Exception) {
                            batch.forEach { PersonalMediaLibraryStore.discardUncommittedImport(context, it) }
                            throw error
                        }
                    }
                    if (duplicates > 0) onMessage(if (java.util.Locale.getDefault().language == "ru") "Трек уже есть в медиатеке" else "Track already in library")
                    if (imported.isEmpty()) return@launch
                    val merged = (existingTracks + imported).distinctBy { it.id }
                    try {
                        withContext(Dispatchers.IO) { PersonalMediaLibraryStore.save(context, merged) }
                    } catch (error: Exception) {
                        withContext(Dispatchers.IO) {
                            imported.forEach { PersonalMediaLibraryStore.discardUncommittedImport(context, it) }
                        }
                        throw error
                    }
                    tracks.clear()
                    tracks.addAll(merged)
                    if (accountSession != null) {
                        try {
                            withContext(Dispatchers.IO) {
                                syncPersonalMediaLibrary(context, accountClient, accountSession)
                            }
                            tracks.clear()
                            tracks.addAll(withContext(Dispatchers.IO) {
                                PersonalMediaLibraryStore.load(context)
                            })
                            onMessage(context.getString(ru.rbarty.ymusence.R.string.library_imported_synced))
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (_: Exception) {
                            // The import is already persisted locally. Keep it available
                            // offline and let the next background/manual sync upload it.
                            onMessage(context.getString(ru.rbarty.ymusence.R.string.library_pending_sync))
                        }
                    } else {
                        onMessage(context.getString(ru.rbarty.ymusence.R.string.library_imported_local))
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    onMessage(context.getString(ru.rbarty.ymusence.R.string.library_operation_failed))
                    tracks.clear()
                    tracks.addAll(PersonalMediaLibraryStore.load(context))
                } finally {
                    busy = false
                }
            }
        }
    }

    // Keep cloud changes from other devices flowing while this screen is open,
    // but do not reuse the manual-operation flag for silent background refreshes.
    // The shared library mutex serializes this with imports and manual sync.
    LaunchedEffect(accountSession?.userId) {
        val session = accountSession ?: return@LaunchedEffect
        var firstSync = true
        while (true) {
            try {
                val merged = syncPersonalMediaLibrary(context, accountClient, session)
                tracks.clear()
                tracks.addAll(merged)
                if (firstSync) onMessage(context.getString(ru.rbarty.ymusence.R.string.library_sync_complete))
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                if (firstSync) onMessage(context.getString(ru.rbarty.ymusence.R.string.library_sync_failed))
            }
            firstSync = false
            delay(45_000L)
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(
            text = androidx.compose.ui.res.stringResource(ru.rbarty.ymusence.R.string.library_description),
            color = Muted,
            fontSize = 12.sp,
            lineHeight = 18.sp
        )
        Button(
            onClick = onSearch,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary)
        ) {
            Text(androidx.compose.ui.res.stringResource(ru.rbarty.ymusence.R.string.music_search_title), color = MaterialTheme.colorScheme.onSecondary)
        }
        if (tracks.isNotEmpty()) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                placeholder = { Text(androidx.compose.ui.res.stringResource(ru.rbarty.ymusence.R.string.library_search_hint), color = Muted) }
            )
        }
        val largeFontScale = androidx.compose.ui.platform.LocalDensity.current.fontScale >= 1.1f
        if (largeFontScale) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = { picker.launch(arrayOf("audio/*")) },
                enabled = !busy,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(15.dp),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
            ) {
                Text(androidx.compose.ui.res.stringResource(ru.rbarty.ymusence.R.string.library_add_tracks), color = MaterialTheme.colorScheme.onPrimary)
            }
            Button(
                onClick = {
                    val session = accountSession
                    if (session == null) {
                        onMessage(context.getString(ru.rbarty.ymusence.R.string.library_sign_in_required))
                    } else if (!busy) {
                        scope.launch {
                            busy = true
                            try {
                                val synced = syncPersonalMediaLibrary(context, accountClient, session)
                                tracks.clear()
                                tracks.addAll(synced)
                                onMessage(context.getString(ru.rbarty.ymusence.R.string.library_sync_complete))
                            } catch (cancelled: CancellationException) {
                                throw cancelled
                            } catch (error: Exception) {
                                onMessage(context.getString(ru.rbarty.ymusence.R.string.library_sync_failed))
                            } finally {
                                busy = false
                            }
                        }
                    }
                },
                enabled = !busy,
                modifier = Modifier.semantics { contentDescription = syncNowDescription },
                shape = RoundedCornerShape(15.dp),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary)
            ) {
                Text("↻", color = MaterialTheme.colorScheme.onSecondary, fontSize = 18.sp)
            }
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Button(
                onClick = { picker.launch(arrayOf("audio/*")) },
                enabled = !busy,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(15.dp),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
            ) {
                Text(androidx.compose.ui.res.stringResource(ru.rbarty.ymusence.R.string.library_add_tracks), color = MaterialTheme.colorScheme.onPrimary)
            }
            Button(
                onClick = {
                    val session = accountSession
                    if (session == null) {
                        onMessage(context.getString(ru.rbarty.ymusence.R.string.library_sign_in_required))
                    } else if (!busy) {
                        scope.launch {
                            busy = true
                            try {
                                val synced = syncPersonalMediaLibrary(context, accountClient, session)
                                tracks.clear()
                                tracks.addAll(synced)
                                onMessage(context.getString(ru.rbarty.ymusence.R.string.library_sync_complete))
                            } catch (cancelled: CancellationException) {
                                throw cancelled
                            } catch (error: Exception) {
                                onMessage(context.getString(ru.rbarty.ymusence.R.string.library_sync_failed))
                            } finally {
                                busy = false
                            }
                        }
                    }
                },
                enabled = !busy,
                modifier = Modifier.semantics { contentDescription = syncNowDescription },
                shape = RoundedCornerShape(15.dp),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary)
            ) {
                Text("↻", color = MaterialTheme.colorScheme.onSecondary, fontSize = 18.sp)
            }
            }
        }
        if (busy) {
            Text(androidx.compose.ui.res.stringResource(ru.rbarty.ymusence.R.string.library_working), color = AccentText, fontSize = 12.sp)
        }
        if (accountSession == null) {
            Text(
                androidx.compose.ui.res.stringResource(ru.rbarty.ymusence.R.string.library_local_only),
                color = Muted,
                fontSize = 11.sp,
                lineHeight = 16.sp
            )
        }
        if (tracks.isEmpty()) {
            Column(
                Modifier.fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(surfaceGradient(listOf(Glass, Deep, Glass)))
                    .border(1.dp, standardThemeOutline(), RoundedCornerShape(22.dp))
                    .padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("♫", color = AccentText, fontSize = 32.sp)
                Text(
                    androidx.compose.ui.res.stringResource(ru.rbarty.ymusence.R.string.library_empty_title),
                    color = Foreground,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    androidx.compose.ui.res.stringResource(ru.rbarty.ymusence.R.string.library_empty_description),
                    color = Muted,
                    fontSize = 12.sp
                )
            }
        } else {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    androidx.compose.ui.res.stringResource(ru.rbarty.ymusence.R.string.library_track_count, filteredTracks.size),
                    color = Muted,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    "⇅  ${androidx.compose.ui.res.stringResource(LibrarySortMode.valueOf(sortMode).label)}",
                    modifier = Modifier.clip(RoundedCornerShape(12.dp))
                        .background(surfaceGradient(listOf(Glass, Deep)))
                        .border(1.dp, standardThemeOutline(), RoundedCornerShape(12.dp))
                        .clickable { sortSheetVisible = true }
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    color = AccentText,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
            if (sortSheetVisible) {
                ModalBottomSheet(
                    onDismissRequest = { sortSheetVisible = false },
                    containerColor = Deep,
                    contentColor = Foreground,
                    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                    tonalElevation = 0.dp,
                    dragHandle = {
                        androidx.compose.foundation.layout.Box(
                            Modifier.padding(top = 12.dp, bottom = 8.dp)
                                .size(width = 42.dp, height = 4.dp)
                                .clip(RoundedCornerShape(50))
                                .background(AccentText.copy(alpha = 0.55f))
                        )
                    }
                ) {
                    Column(
                        Modifier.fillMaxWidth()
                            .background(surfaceGradient(listOf(Glass, Deep, Glass)))
                            .padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 28.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            androidx.compose.ui.res.stringResource(ru.rbarty.ymusence.R.string.ui_sort_heading),
                            color = Foreground,
                            fontSize = 19.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            androidx.compose.ui.res.stringResource(ru.rbarty.ymusence.R.string.ui_sort_description),
                            color = Muted,
                            fontSize = 12.sp
                        )
                        Text(
                            androidx.compose.ui.res.stringResource(ru.rbarty.ymusence.R.string.library_reset_filters),
                            modifier = Modifier.fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(Glass.copy(alpha = 0.55f))
                                .border(1.dp, standardThemeOutline(), RoundedCornerShape(16.dp))
                                .clickable(enabled = sortMode != "ADDED") {
                                    sortMode = "ADDED"
                                    sortSheetVisible = false
                                }
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            color = if (sortMode != "ADDED") AccentText else Muted.copy(alpha = 0.5f),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        LibrarySortMode.values().forEach { option ->
                            val selected = sortMode == option.name
                            Row(
                                Modifier.fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(
                                        if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                                        else Glass.copy(alpha = 0.55f)
                                    )
                                    .border(
                                        1.dp,
                                        standardThemeOutline(),
                                        RoundedCornerShape(16.dp)
                                    )
                                    .clickable {
                                        sortMode = option.name
                                        sortSheetVisible = false
                                    }
                                    .padding(horizontal = 16.dp, vertical = 15.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Text(
                                    if (selected) "●" else "○",
                                    color = if (selected) AccentText else Muted,
                                    fontSize = 18.sp
                                )
                                Text(
                                    androidx.compose.ui.res.stringResource(option.label),
                                    modifier = Modifier.weight(1f),
                                    color = if (selected) Foreground else Muted,
                                    fontSize = 14.sp,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                                )
                                if (selected) {
                                    Text("✓", color = AccentText, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
            if (filteredTracks.isEmpty()) {
                Text(androidx.compose.ui.res.stringResource(ru.rbarty.ymusence.R.string.library_search_empty), color = Muted, fontSize = 12.sp)
            } else filteredTracks.forEach { track ->
                val artwork = remember(track.id) { PersonalMediaLibraryStore.loadArtwork(context, track) }
                Row(
                    Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(19.dp))
                        .background(surfaceGradient(listOf(Glass, Deep, Glass)))
                        .border(1.dp, standardThemeOutline(), RoundedCornerShape(19.dp))
                        .padding(13.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    androidx.compose.foundation.layout.Box(
                        Modifier.size(46.dp).clip(RoundedCornerShape(13.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        if (artwork != null) {
                            Image(artwork.asImageBitmap(), contentDescription = track.title, modifier = Modifier.size(46.dp), contentScale = ContentScale.Crop)
                        } else {
                            MusicArtworkPlaceholder(Modifier.size(46.dp))
                        }
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(track.title, color = Foreground, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, maxLines = 2)
                        Text(
                            listOfNotNull(track.artist.takeIf { it.isNotBlank() }, cleanOptionalTrackMetadata(track.album)).joinToString(" • ")
                                .ifBlank { androidx.compose.ui.res.stringResource(ru.rbarty.ymusence.R.string.library_unknown_artist) },
                            color = Muted,
                            fontSize = 11.sp,
                            maxLines = 1
                        )
                    }
                    Text(
                        "▶",
                        modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { onPlay(track) }
                            .semantics { contentDescription = playTrackDescription }
                            .padding(horizontal = 8.dp, vertical = 7.dp),
                        color = MaterialTheme.colorScheme.primary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "×",
                        modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable(
                            enabled = !busy && track.id !in deletingTrackIds
                        ) {
                            PersonalMediaLibraryStore.remove(context, track)
                            tracks.remove(track)
                            val session = accountSession
                            if (session != null) {
                                deletingTrackIds = deletingTrackIds + track.id
                                scope.launch {
                                    try {
                                        withContext(Dispatchers.IO) {
                                            // Send the tombstone even when this device has no cached storage path.
                                            // A failed request leaves the local marker for the next sync retry.
                                            accountClient.deletePersonalLibraryTrack(session, track.id, track.storagePath)
                                            PersonalMediaLibraryStore.clearDeleted(context, track.id)
                                        }
                                    } catch (cancelled: CancellationException) {
                                        throw cancelled
                                    } catch (error: Exception) {
                                        // The local file is already removed and its tombstone
                                        // remains queued for the next successful sync.
                                        onMessage(context.getString(ru.rbarty.ymusence.R.string.library_pending_sync))
                                    } finally {
                                        deletingTrackIds = deletingTrackIds - track.id
                                    }
                                }
                            }
                        }.semantics { contentDescription = removeTrackDescription }
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        color = MaterialTheme.colorScheme.error,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}
