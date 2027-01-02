package ru.rbarty.ymusence.media

import android.graphics.Bitmap
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.delay
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.CancellationException
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

private data class AudiusSearchTrack(
    val id: String,
    val title: String,
    val artist: String,
    val artworkUrl: String?,
    val durationSeconds: Int
) {
    val streamUrl: String
        get() = "https://api.audius.co/v1/tracks/${URLEncoder.encode(id, "UTF-8")}/stream?app_name=RMusEnce"
}

@Composable
internal fun OnlineMusicSearchScreen(
    onAdded: (String) -> Unit,
    onPlay: (PersonalLibraryTrack) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<AudiusSearchTrack>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var searched by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }

    LaunchedEffect(query) {
        val requested = query.trim()
        results = emptyList()
        error = ""
        searched = false
        loading = requested.isNotEmpty()
        if (requested.isEmpty()) return@LaunchedEffect
        try {
            delay(350)
            results = searchAudius(requested)
            searched = true
            if (results.isEmpty()) error = context.getString(ru.rbarty.ymusence.R.string.music_search_empty)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            error = context.getString(ru.rbarty.ymusence.R.string.music_search_failed)
        } finally {
            loading = false
        }
    }

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            stringResource(ru.rbarty.ymusence.R.string.music_search_description),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 12.sp,
            lineHeight = 18.sp
        )
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            label = { Text(stringResource(ru.rbarty.ymusence.R.string.music_search_hint)) }
        )
        if (loading) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                CircularProgressIndicator(modifier = Modifier.size(26.dp), strokeWidth = 2.dp)
            }
        }
        if (error.isNotBlank()) {
            Text(error, color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
        }
        if (searched && !loading && results.isNotEmpty()) {
            Text(
                stringResource(ru.rbarty.ymusence.R.string.music_search_results, results.size),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold
            )
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                results.forEach { track ->
                    AudiusTrackRow(
                        track = track,
                        onAdd = {
                            scope.launch {
                                try {
                                    val saved = withContext(Dispatchers.IO) {
                                        PersonalMediaLibraryStore.addOnline(
                                            context = context,
                                            title = track.title,
                                            artist = track.artist,
                                            streamUrl = track.streamUrl,
                                            artworkUrl = track.artworkUrl
                                        )
                                    }
                                    onAdded(context.getString(ru.rbarty.ymusence.R.string.music_search_added, saved.title))
                                } catch (_: Exception) {
                                    error = context.getString(ru.rbarty.ymusence.R.string.music_search_failed)
                                }
                            }
                        },
                        onPlay = {
                            scope.launch {
                                try {
                                    val saved = withContext(Dispatchers.IO) {
                                        PersonalMediaLibraryStore.addOnline(
                                            context = context,
                                            title = track.title,
                                            artist = track.artist,
                                            streamUrl = track.streamUrl,
                                            artworkUrl = track.artworkUrl
                                        )
                                    }
                                    onPlay(saved)
                                } catch (_: Exception) {
                                    error = context.getString(ru.rbarty.ymusence.R.string.music_search_failed)
                                }
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun AudiusTrackRow(
    track: AudiusSearchTrack,
    onAdd: () -> Unit,
    onPlay: () -> Unit
) {
    val playLabel = stringResource(ru.rbarty.ymusence.R.string.music_search_play)
    val addLabel = stringResource(ru.rbarty.ymusence.R.string.music_search_add)
    val artwork by produceState<Bitmap?>(initialValue = null, track.artworkUrl) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val url = track.artworkUrl ?: return@runCatching null
                val connection = URL(url).openConnection() as HttpURLConnection
                connection.connectTimeout = 6000
                connection.readTimeout = 6000
                connection.instanceFollowRedirects = true
                try {
                    if (connection.responseCode == 200) connection.inputStream.use { BitmapFactory.decodeStream(it) } else null
                } finally {
                    connection.disconnect()
                }
            }.getOrNull()
        }
    }
    Row(
        Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        androidx.compose.foundation.layout.Box(
            Modifier.size(46.dp).clip(RoundedCornerShape(8.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center
        ) {
            if (artwork != null) {
                Image(artwork!!.asImageBitmap(), contentDescription = track.title,
                    modifier = Modifier.size(46.dp), contentScale = ContentScale.Crop)
            } else {
                Text("♫", color = MaterialTheme.colorScheme.primary, fontSize = 20.sp)
            }
        }
        Column(Modifier.weight(1f)) {
            Text(track.title, color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold, maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            Text(track.artist, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp,
                maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        }
        androidx.compose.material3.IconButton(onClick = onPlay) {
            Text("▶", fontSize = 19.sp, color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.semantics { contentDescription = playLabel })
        }
        androidx.compose.material3.IconButton(onClick = onAdd) {
            Text("+", fontSize = 24.sp, color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.semantics { contentDescription = addLabel })
        }
    }
}

internal fun normalizeSearch(value: String): String =
    value.lowercase(java.util.Locale.ROOT).replace('ё', 'е')
        .replace(Regex("[^\\p{L}\\p{N}]+"), " ").trim()

internal fun musicSearchFieldScore(fieldValue: String, hintValue: String): Int {
    val field = normalizeSearch(fieldValue)
    val hint = normalizeSearch(hintValue)
    if (field.isBlank() || hint.isBlank()) return 0
    if (field == hint) return 260
    if (field.contains(hint)) return 190
    val tokens = hint.split(" ").filter { it.isNotBlank() }.distinct()
    val words = field.split(" ").filter { it.isNotBlank() }
    if (tokens.isEmpty() || words.isEmpty()) return 0
    val matched = tokens.count { token ->
        words.any { word -> word == token || (token.length >= 3 && word.startsWith(token)) }
    }
    if (matched == tokens.size) return 145 + matched * 5
    val minimum = if (tokens.size <= 2) tokens.size else (tokens.size * 0.6).toInt().coerceAtLeast(2)
    return if (matched >= minimum) 55 + matched * 12 else 0
}

private suspend fun searchAudius(query: String): List<AudiusSearchTrack> {
    val normalized = normalizeSearch(query)
    val parts = query.split(Regex("\\s+[—–:]\\s+|\\s+-\\s+"))
        .map(::normalizeSearch).filter { it.isNotBlank() }.distinct()
    // A query written as "artist — track" or "track — artist" is treated
    // as two fields instead of being expanded into unrelated one-word searches.
    val variants = buildList {
        add(query.trim())
        if (normalized != query.trim()) {
            // Keep the user's original word order. Guessing which side of a
            // separator is the artist based on string length breaks for short
            // artist names and long track titles.
            add(normalized)
        }
        if (parts.size == 2) addAll(parts)
        else if (normalized.contains(' ')) {
            add(normalized.substringAfter(' '))
            add(normalized.substringBefore(' '))
        }
    }.filter { it.isNotBlank() }.distinct().take(4)

    val responses = coroutineScope {
        variants.map { variant ->
            async {
                try {
                    Result.success(requestAudius(variant, autocomplete = false))
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    Result.failure<List<AudiusSearchTrack>>(error)
                }
            }
        }.map { it.await() }
    }

    val found = mutableListOf<AudiusSearchTrack>()
    var succeeded = false
    var failure: Exception? = null
    responses.forEach { response ->
        response.onSuccess { found.addAll(it); succeeded = true }
            .onFailure { failure = it as? Exception }
    }
    if (!succeeded) throw failure ?: IllegalStateException("Music search failed")

    fun match(field: String, hint: String): Int = musicSearchFieldScore(field, hint)
    fun score(track: AudiusSearchTrack): Int {
        val title = normalizeSearch(track.title)
        val artist = normalizeSearch(track.artist)
        if (parts.size == 2) {
            return maxOf(
                musicSearchPairScore(title, artist, parts[0], parts[1]),
                musicSearchPairScore(title, artist, parts[1], parts[0])
            )
        }
        val titleScore = match(title, normalized)
        val artistScore = match(artist, normalized)
        val combinedScore = maxOf(match("$title $artist", normalized), match("$artist $title", normalized))
        return maxOf(titleScore, artistScore, combinedScore).takeIf { it >= 145 }?.let { it +
            (if (titleScore > 0 && artistScore > 0) 25 else 0) } ?: 0
    }

    val ranked = found.distinctBy { it.id }
        .map { it to score(it) }
        .sortedWith(compareByDescending<Pair<AudiusSearchTrack, Int>> { it.second }
            .thenBy { it.first.title.lowercase(java.util.Locale.ROOT) })
    val exact = ranked.filter { it.second > 0 }
    if (exact.isNotEmpty()) return exact.take(20).map { it.first }
    // Fall back to title matches when uploader metadata differs from the artist.
    val hints = if (parts.size == 2) parts else listOf(normalized, normalized.substringBefore(' '), normalized.substringAfter(' '))
    return ranked.map { it.first }.map { track -> track to hints.maxOf { musicSearchFieldScore(track.title, it) } }
        .filter { it.second >= 145 }.sortedByDescending { it.second }.take(20).map { it.first }
}

internal fun musicSearchPairScore(title: String, artist: String, firstHint: String, secondHint: String): Int {
    val titleScore = musicSearchFieldScore(title, firstHint)
    val artistScore = musicSearchFieldScore(artist, secondHint)
    // A separated artist/title query must match both fields fully; partial token
    // overlap is too permissive and was returning dozens of unrelated tracks.
    return if (titleScore >= 145 && artistScore >= 145) titleScore + artistScore else 0
}

private suspend fun requestAudius(query: String, autocomplete: Boolean): List<AudiusSearchTrack> = withContext(Dispatchers.IO) {
    val encoded = URLEncoder.encode(query, "UTF-8")
    val endpoints = if (autocomplete) {
        listOf("https://api.audius.co/v1/search/autocomplete?query=$encoded&kind=tracks&limit=100&app_name=RMusEnce")
    } else {
        listOf(
            "https://api.audius.co/v1/tracks/search?query=$encoded&limit=100&app_name=RMusEnce",
            "https://api.audius.co/v1/search/full?query=$encoded&kind=tracks&limit=100&app_name=RMusEnce"
        )
    }

    fun collectTracks(value: Any?, output: MutableList<AudiusSearchTrack>) {
        when (value) {
            is org.json.JSONArray -> {
                for (index in 0 until value.length()) collectTracks(value.opt(index), output)
            }
            is JSONObject -> {
                val id = value.optString("id").takeIf { it.isNotBlank() }
                val title = value.optString("title").trim()
                val user = value.optJSONObject("user")
                if (id != null && title.isNotBlank() && user != null &&
                    value.optBoolean("is_streamable", true)
                ) {
                    val artist = value.optString("artist").trim().takeUnless { it.isBlank() || it == "null" }
                        ?: user.optString("name").trim().ifBlank { "Unknown artist" }
                    val artwork = value.optJSONObject("artwork")
                    val artworkUrl = artwork?.optString("480x480")?.takeIf { it.startsWith("https://") }
                        ?: artwork?.optString("150x150")?.takeIf { it.startsWith("https://") }
                    output.add(AudiusSearchTrack(id, title, artist, artworkUrl, value.optInt("duration")))
                    return
                }
                val keys = value.keys()
                while (keys.hasNext()) collectTracks(value.opt(keys.next()), output)
            }
        }
    }

    var lastFailure: Exception? = null
    var successfulResponse = false
    for (endpoint in endpoints) {
        val connection = URL(endpoint).openConnection() as HttpURLConnection
        connection.requestMethod = "GET"
        connection.connectTimeout = 9000
        connection.readTimeout = 12000
        connection.setRequestProperty("Accept", "application/json")
        connection.setRequestProperty("User-Agent", "R.MusEnce Android")
        try {
            if (connection.responseCode !in 200..299) {
                lastFailure = IllegalStateException("Music search request failed")
                continue
            }
            val response = JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
            val tracks = mutableListOf<AudiusSearchTrack>()
            collectTracks(response.opt("data"), tracks)
            successfulResponse = true
            if (tracks.isNotEmpty()) return@withContext tracks.distinctBy { it.id }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            lastFailure = error
        } finally {
            connection.disconnect()
        }
    }
    if (!successfulResponse) throw lastFailure ?: IllegalStateException("No successful Audius response")
    emptyList()
}
