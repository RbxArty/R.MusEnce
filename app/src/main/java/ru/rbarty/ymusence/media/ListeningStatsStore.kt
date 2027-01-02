package ru.rbarty.ymusence.media

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

data class ArtistStat(val name: String, val timeMs: Long, val plays: Int)
data class TrackStat(val title: String, val artist: String, val timeMs: Long, val plays: Int)
data class LibraryListeningStat(val plays: Int = 0, val lastPlayedAt: Long = 0L)
data class DayStat(val date: String, val timeMs: Long, val plays: Int)
data class ListeningStreakSnapshot(
    val currentDays: Int = 0,
    val bestDays: Int = 0,
    val activeDays: Int = 0,
    val lastActiveDate: String? = null
)
data class YearlyWrappedSnapshot(
    val year: Int,
    val timeMs: Long,
    val plays: Int,
    val uniqueTracks: Int,
    val uniqueArtists: Int,
    val activeDays: Int,
    val topArtists: List<ArtistStat>,
    val topTracks: List<TrackStat>,
    val activityByHour: List<Long> = List(24) { 0L }
)
data class StatsSnapshot(
    val timeMs: Long = 0, val plays: Int = 0, val tracks: Int = 0,
    val artists: List<ArtistStat> = emptyList(),
    val topTracksByTime: List<TrackStat> = emptyList(),
    val topTracksByPlays: List<TrackStat> = emptyList(),
    val apps: Map<String, Long> = emptyMap(), val days: List<DayStat> = emptyList()
)

/**
 * Collapses package/build variants into the same statistics bucket without
 * changing the display-name resolver used by Rich Presence.
 */
internal fun canonicalStatisticsAppName(packageOrLabel: String, displayLabel: String = ""): String {
    val raw = packageOrLabel.trim()
    val normalized = raw.lowercase(Locale.ROOT)
    val label = displayLabel.trim().lowercase(Locale.ROOT)

    val ownPackages = setOf(
        "ru.rbarty.ymusence",
        "ru.rbarty.ymusence.debug",
        "ru.rbarty.ymusence.release",
        "ru.rbxarty.y.musence",
        "ru.rbxarty.y.musence.debug",
        "ru.rbxarty.y.musence.release",
        "r.musence",
        "d.musence"
    )
    if (normalized in ownPackages) return "R.MusEnce"

    val resolved = MediaAppNames.displayName(raw, displayLabel.ifBlank { raw })
    val resolvedKey = resolved.trim().lowercase(Locale.ROOT)
    if (resolvedKey in setOf("r.musence", "d.musence") || resolvedKey in ownPackages) {
        return "R.MusEnce"
    }

    if (normalized == "ru.yandex.music" ||
        normalized.startsWith("ru.yandex.music.") ||
        label.startsWith("яндекс музыка") ||
        label.startsWith("yandex music") ||
        label.startsWith("yandex музыка") ||
        resolvedKey.startsWith("яндекс музыка") ||
        resolvedKey.startsWith("yandex music") ||
        resolvedKey.startsWith("yandex музыка")
    ) return "Яндекс Музыка"

    return resolved.ifBlank { "Unknown" }
}

object ListeningStatsStore {
    private const val PREF = "listening_statistics"
    private const val KEY = "history_v1"
    private const val MAX_DELTA = 3_000L
    private val lock = Any()
    private var prefs: android.content.SharedPreferences? = null
    private var root = JSONObject()
    private var last: MusicTrack? = null
    private var lastKey: String? = null
    private var wasPlaying = false
    private var collectionEnabled = true
    private var lastElapsed = 0L
    private var lastWall = 0L
    private val flow = MutableStateFlow(StatsSnapshot())
    val snapshot = flow.asStateFlow()

    fun initialize(context: Context) = synchronized(lock) {
        if (prefs != null) return@synchronized
        prefs = context.applicationContext.getSharedPreferences(PREF, Context.MODE_PRIVATE)
        collectionEnabled = context.applicationContext
            .getSharedPreferences("presence_draft", Context.MODE_PRIVATE)
            .getBoolean("collect_statistics", true)
        root = runCatching { JSONObject(prefs!!.getString(KEY, "{}")!!) }.getOrElse { JSONObject() }
        archiveCompletedWrappedYears()
        refresh()
    }

    fun setCollectionEnabled(enabled: Boolean) = synchronized(lock) {
        if (collectionEnabled == enabled) return@synchronized
        if (!enabled && prefs != null && last != null && wasPlaying) {
            val elapsed = android.os.SystemClock.elapsedRealtime()
            val wall = System.currentTimeMillis()
            val delta = (elapsed - lastElapsed).coerceIn(0L, MAX_DELTA)
            if (delta > 0L) addTime(last!!, delta, lastWall)
            prefs?.edit()?.putString(KEY, root.toString())?.apply()
            last = null
            lastKey = null
            wasPlaying = false
            lastElapsed = elapsed
            lastWall = wall
            refresh()
        }
        collectionEnabled = enabled
    }

    fun record(track: MusicTrack?) = synchronized(lock) {
        if (prefs == null || !collectionEnabled) return@synchronized
        // Short-form video feeds can expose MediaSession metadata, but they
        // are not music players and must not enter listening statistics.
        val eligibleTrack = track?.takeUnless {
            isExcludedStatisticsSource(it.packageName, it.sourceAppName)
        }
        val normalizedTrack = eligibleTrack?.copy(
            title = TrackMetadataSanitizer.cleanTitle(eligibleTrack.title),
            artist = TrackMetadataSanitizer.cleanArtist(eligibleTrack.artist)
        )
        val elapsed = android.os.SystemClock.elapsedRealtime()
        val wall = System.currentTimeMillis()
        val key = normalizedTrack?.let { trackKey(it.artist, it.title) }
        if (last != null && wasPlaying) {
            val sameTrackContinuouslyPlaying = normalizedTrack?.isPlaying == true && key == lastKey
            val delta = estimateListeningDeltaMs(
                wallDeltaMs = elapsed - lastElapsed,
                previousPositionMs = last!!.positionMs,
                currentPositionMs = normalizedTrack?.positionMs ?: last!!.positionMs,
                sameTrackContinuouslyPlaying = sameTrackContinuouslyPlaying,
                maxFallbackDeltaMs = MAX_DELTA
            )
            if (delta > 0L) addTime(last!!, delta, lastWall)
        }
        val started = normalizedTrack?.isPlaying == true && (!wasPlaying || key != lastKey)
        if (normalizedTrack?.isPlaying == true && normalizedTrack.title.isNotBlank()) {
            // Register the track independently of the play-transition detector.
            // This keeps unique-track counting reliable when Android reconnects
            // to an already-playing MediaSession.
            val item = trackEntry(day(wall), normalizedTrack)
            item.put("title", normalizedTrack.title.trim()).put("artist", normalizedTrack.artist.trim())
        }
        if (started) addPlay(normalizedTrack!!, wall)
        last = normalizedTrack
        lastKey = key
        wasPlaying = normalizedTrack?.isPlaying == true
        lastElapsed = elapsed
        lastWall = wall
        if (started || track == null || elapsed % 5_000L < 1_100L) {
            prefs?.edit()?.putString(KEY, root.toString())?.apply()
        }
        refresh()
    }

    fun snapshotFor(period: String) = synchronized(lock) { build(period) }

    private const val ACTIVE_DAY_THRESHOLD_MS = 5 * 60 * 1000L
    private const val WRAPPED_ARCHIVE_KEY = "wrapped_archive_v1"

    fun listeningStreak(): ListeningStreakSnapshot = synchronized(lock) {
        val today = LocalDate.now()
        val daysObject = root.optJSONObject("days") ?: JSONObject()
        val active = mutableSetOf<LocalDate>()
        val keys = daysObject.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            val date = runCatching { LocalDate.parse(key) }.getOrNull() ?: continue
            val data = daysObject.optJSONObject(key) ?: continue
            if (data.optLong("time") >= ACTIVE_DAY_THRESHOLD_MS) active += date
        }
        val ordered = active.sorted()
        var best = 0
        var run = 0
        var previous: LocalDate? = null
        ordered.forEach { date ->
            run = if (previous != null && previous!!.plusDays(1) == date) run + 1 else 1
            best = maxOf(best, run)
            previous = date
        }
        val lastActive = ordered.lastOrNull()
        val currentEnd = when {
            today in active -> today
            today.minusDays(1) in active -> today.minusDays(1)
            else -> null
        }
        var current = 0
        if (currentEnd != null) {
            var cursor: LocalDate = currentEnd
            while (cursor in active) {
                current++
                cursor = cursor.minusDays(1)
            }
        }
        ListeningStreakSnapshot(current, best, active.size, lastActive?.toString())
    }

    fun wrappedForYear(year: Int): YearlyWrappedSnapshot = synchronized(lock) {
        buildWrapped(year)
    }

    fun saveViewedWrapped(snapshot: YearlyWrappedSnapshot) = synchronized(lock) {
        if (snapshot.timeMs > 0L) {
            val archive = runCatching {
                JSONObject(prefs?.getString(WRAPPED_ARCHIVE_KEY, "{}") ?: "{}")
            }.getOrElse { JSONObject() }
            val key = snapshot.year.toString()
            if (!archive.has(key)) {
                archive.put(key, wrappedToJson(snapshot))
                prefs?.edit()?.putString(WRAPPED_ARCHIVE_KEY, archive.toString())?.apply()
            }
        }
    }

    fun archiveCompletedWrappedYears() = synchronized(lock) {
        val currentYear = LocalDate.now().year
        val archive = runCatching {
            JSONObject(prefs?.getString(WRAPPED_ARCHIVE_KEY, "{}") ?: "{}")
        }.getOrElse { JSONObject() }
        val days = root.optJSONObject("days") ?: JSONObject()
        val completedYears = mutableSetOf<Int>()
        val keys = days.keys()
        while (keys.hasNext()) {
            val date = runCatching { LocalDate.parse(keys.next()) }.getOrNull() ?: continue
            if (date.year < currentYear) completedYears += date.year
        }
        var changed = false
        completedYears.sorted().forEach { year ->
            if (!archive.has(year.toString())) {
                archive.put(year.toString(), wrappedToJson(buildWrapped(year)))
                changed = true
            }
        }
        if (changed) prefs?.edit()?.putString(WRAPPED_ARCHIVE_KEY, archive.toString())?.apply()
    }

    fun archivedWrappedYears(): List<Int> = synchronized(lock) {
        archiveCompletedWrappedYears()
        val archive = runCatching {
            JSONObject(prefs?.getString(WRAPPED_ARCHIVE_KEY, "{}") ?: "{}")
        }.getOrElse { JSONObject() }
        val years = mutableListOf<Int>()
        val keys = archive.keys()
        while (keys.hasNext()) keys.next().toIntOrNull()?.let(years::add)
        years.sortedDescending()
    }

    fun archivedWrapped(year: Int): YearlyWrappedSnapshot? = synchronized(lock) {
        val archive = runCatching {
            JSONObject(prefs?.getString(WRAPPED_ARCHIVE_KEY, "{}") ?: "{}")
        }.getOrElse { JSONObject() }
        val data = archive.optJSONObject(year.toString()) ?: return@synchronized null
        wrappedFromJson(data)
    }

    /** Returns immutable local Wrapped snapshots for account synchronization. */
    fun wrappedArchiveJson(): Map<Int, String> = synchronized(lock) {
        archiveCompletedWrappedYears()
        val archive = runCatching {
            JSONObject(prefs?.getString(WRAPPED_ARCHIVE_KEY, "{}") ?: "{}")
        }.getOrElse { JSONObject() }
        val result = linkedMapOf<Int, String>()
        val keys = archive.keys()
        while (keys.hasNext()) {
            val year = keys.next().toIntOrNull() ?: continue
            val data = archive.optJSONObject(year.toString()) ?: continue
            result[year] = data.toString()
        }
        result
    }

    /** Cloud snapshots are canonical for their account and replace stale local copies. */
    fun mergeWrappedArchiveJson(remote: Map<Int, String>) = synchronized(lock) {
        if (remote.isEmpty()) return@synchronized
        val archive = runCatching {
            JSONObject(prefs?.getString(WRAPPED_ARCHIVE_KEY, "{}") ?: "{}")
        }.getOrElse { JSONObject() }
        var changed = false
        remote.forEach { (year, raw) ->
            if (year !in 2000..9999) return@forEach
            val snapshot = runCatching { JSONObject(raw) }.getOrNull() ?: return@forEach
            if (snapshot.optInt("year", year) != year) return@forEach
            archive.put(year.toString(), snapshot)
            changed = true
        }
        if (changed) prefs?.edit()?.putString(WRAPPED_ARCHIVE_KEY, archive.toString())?.apply()
    }

    private fun buildWrapped(year: Int): YearlyWrappedSnapshot {
        val daysObject = root.optJSONObject("days") ?: JSONObject()
        var time = 0L
        var plays = 0
        val trackRows = linkedMapOf<String, MutableList<Any>>()
        val artistRows = linkedMapOf<String, MutableList<Any>>()
        var activeDays = 0
        val activityByHour = LongArray(24)
        val keys = daysObject.keys()
        while (keys.hasNext()) {
            val dateKey = keys.next()
            val date = runCatching { LocalDate.parse(dateKey) }.getOrNull() ?: continue
            if (date.year != year) continue
            val data = daysObject.optJSONObject(dateKey) ?: continue
            val dailyTime = data.optLong("time")
            time += dailyTime
            plays += data.optInt("plays")
            if (dailyTime >= ACTIVE_DAY_THRESHOLD_MS) activeDays++
            val dailyHours = data.optJSONArray("hours")
            if (dailyHours != null) {
                for (hour in 0 until minOf(24, dailyHours.length())) {
                    activityByHour[hour] += dailyHours.optLong(hour)
                }
            }
            val dailyArtists = data.optJSONObject("artists") ?: JSONObject()
            val artistKeys = dailyArtists.keys()
            while (artistKeys.hasNext()) {
                val key = artistKeys.next()
                val artist = dailyArtists.optJSONObject(key) ?: continue
                val row = artistRows.getOrPut(key) { mutableListOf(artist.optString("name"), 0L, 0) }
                row[1] = (row[1] as Long) + artist.optLong("time")
                row[2] = (row[2] as Int) + artist.optInt("plays")
            }
            val dailyTracks = data.optJSONObject("tracks") ?: JSONObject()
            val trackKeys = dailyTracks.keys()
            while (trackKeys.hasNext()) {
                val key = trackKeys.next()
                val track = dailyTracks.optJSONObject(key) ?: continue
                val row = trackRows.getOrPut(key) { mutableListOf(track.optString("title"), track.optString("artist"), 0L, 0) }
                row[2] = (row[2] as Long) + track.optLong("time")
                row[3] = (row[3] as Int) + track.optInt("plays")
            }
        }
        val artists = artistRows.values.mapNotNull {
            val name = TrackMetadataSanitizer.cleanArtist(it[0] as String)
            if (name.isBlank()) null else ArtistStat(name, it[1] as Long, it[2] as Int)
        }.sortedByDescending { it.timeMs }
        val tracks = trackRows.values.mapNotNull {
            val title = TrackMetadataSanitizer.cleanTitle(it[0] as String)
            if (title.isBlank()) null else TrackStat(title, TrackMetadataSanitizer.cleanArtist(it[1] as String), it[2] as Long, it[3] as Int)
        }.sortedByDescending { it.timeMs }
        return YearlyWrappedSnapshot(year, time, plays, trackRows.size, artistRows.size, activeDays, artists.take(10), tracks.take(10), activityByHour.toList())
    }

    private fun wrappedToJson(value: YearlyWrappedSnapshot) = JSONObject()
        .put("year", value.year).put("timeMs", value.timeMs).put("plays", value.plays)
        .put("uniqueTracks", value.uniqueTracks).put("uniqueArtists", value.uniqueArtists)
        .put("activeDays", value.activeDays)
        .put("activityByHour", org.json.JSONArray().apply { value.activityByHour.forEach { put(it) } })
        .put("topArtists", org.json.JSONArray().apply {
            value.topArtists.forEach { put(JSONObject().put("name", it.name).put("timeMs", it.timeMs).put("plays", it.plays)) }
        })
        .put("topTracks", org.json.JSONArray().apply {
            value.topTracks.forEach { put(JSONObject().put("title", it.title).put("artist", it.artist).put("timeMs", it.timeMs).put("plays", it.plays)) }
        })

    private fun wrappedFromJson(data: JSONObject): YearlyWrappedSnapshot {
        val artistsJson = data.optJSONArray("topArtists") ?: org.json.JSONArray()
        val tracksJson = data.optJSONArray("topTracks") ?: org.json.JSONArray()
        val artists = (0 until artistsJson.length()).mapNotNull { i ->
            artistsJson.optJSONObject(i)?.let { ArtistStat(it.optString("name"), it.optLong("timeMs"), it.optInt("plays")) }
        }
        val tracks = (0 until tracksJson.length()).mapNotNull { i ->
            tracksJson.optJSONObject(i)?.let { TrackStat(it.optString("title"), it.optString("artist"), it.optLong("timeMs"), it.optInt("plays")) }
        }
        return YearlyWrappedSnapshot(
            data.optInt("year"), data.optLong("timeMs"), data.optInt("plays"),
            data.optInt("uniqueTracks"), data.optInt("uniqueArtists"), data.optInt("activeDays"),
            artists, tracks,
            (data.optJSONArray("activityByHour") ?: org.json.JSONArray()).let { hours ->
                List(24) { hour -> hours.optLong(hour) }
            }
        )
    }

    /** Aggregate play count and most recent play timestamp for library sorting. */
    fun libraryTrackStats(): Map<String, LibraryListeningStat> = synchronized(lock) {
        val result = linkedMapOf<String, LibraryListeningStat>()
        val days = root.optJSONObject("days") ?: return@synchronized result
        val dayKeys = days.keys()
        while (dayKeys.hasNext()) {
            val dayKey = dayKeys.next()
            val date = runCatching { LocalDate.parse(dayKey) }.getOrNull() ?: continue
            val data = days.optJSONObject(dayKey) ?: continue
            val tracks = data.optJSONObject("tracks") ?: continue
            val keys = tracks.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val track = tracks.optJSONObject(key) ?: continue
                val dateMillis = runCatching {
                    date.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
                }.getOrDefault(0L)
                val playedAt = track.optLong("lastPlayedAt", 0L).takeIf { it > 0L } ?: dateMillis
                val old = result[key] ?: LibraryListeningStat()
                result[key] = LibraryListeningStat(
                    plays = old.plays + track.optInt("plays"),
                    lastPlayedAt = maxOf(old.lastPlayedAt, playedAt)
                )
            }
        }
        result
    }

    fun snapshotForDate(date: String) = synchronized(lock) { build("all", date) }

    fun exportHistoryJson(): String = synchronized(lock) {
        prefs?.edit()?.putString(KEY, root.toString())?.apply()
        JSONObject()
            .put("format", "rmusence-listening-history")
            .put("version", 1)
            .put("history", JSONObject(root.toString()))
            // Compact JSON avoids transferring indentation whitespace for large histories.
            .toString()
    }

    fun importHistoryJson(raw: String): Boolean = synchronized(lock) {
        runCatching {
            val backup = JSONObject(raw)
            require(backup.optString("format") == "rmusence-listening-history")
            require(backup.optInt("version") == 1)
            val imported = backup.optJSONObject("history")
                ?: throw IllegalArgumentException("Missing listening history")
            val importedDays = imported.optJSONObject("days")
                ?: throw IllegalArgumentException("Missing listening days")
            require(importedDays.length() > 0) { "Backup contains no listening history" }
            val storage = prefs ?: throw IllegalStateException("Statistics store is not initialized")
            val replacement = JSONObject(imported.toString())
            if (!storage.edit().putString(KEY, replacement.toString()).commit()) {
                throw IllegalStateException("Could not save listening history")
            }
            root = replacement
            last = null
            lastKey = null
            wasPlaying = false
            lastElapsed = 0L
            lastWall = 0L
            refresh()
            true
        }.getOrDefault(false)
    }

    /** Replaces a single calendar-day bucket received from the chunked cloud sync. */
    fun replaceHistoryDay(day: String, rawDayJson: String): Boolean = synchronized(lock) {
        runCatching {
            LocalDate.parse(day)
            val replacementDay = JSONObject(rawDayJson)
            val storage = prefs ?: throw IllegalStateException("Statistics store is not initialized")
            val replacementRoot = JSONObject(root.toString())
            val days = replacementRoot.optJSONObject("days") ?: JSONObject().also {
                replacementRoot.put("days", it)
            }
            days.put(day, replacementDay)
            if (!storage.edit().putString(KEY, replacementRoot.toString()).commit()) {
                throw IllegalStateException("Could not save synchronized history day")
            }
            root = replacementRoot
            refresh()
            true
        }.getOrDefault(false)
    }
    // Keep statistics aliases independent from Rich Presence's app-name mapping.
    private fun statisticsAppName(packageOrLabel: String, displayLabel: String = ""): String =
        canonicalStatisticsAppName(packageOrLabel, displayLabel)

    private fun isExcludedStatisticsSource(packageName: String, sourceAppName: String): Boolean {
        val pkg = packageName.trim().lowercase(Locale.ROOT)
        val label = sourceAppName.trim().lowercase(Locale.ROOT)
        return pkg in setOf(
            "com.zhiliaoapp.musically",
            "com.ss.android.ugc.trill",
            "com.ss.android.ugc.aweme"
        ) || label == "tiktok" || label == "tik tok"
    }

    private fun isExcludedStatisticsLabel(label: String): Boolean {
        val normalized = label.trim().lowercase(Locale.ROOT)
        return normalized == "tiktok" || normalized == "tik tok"
    }

    private fun norm(value: String) = value.trim().lowercase(Locale.ROOT).replace(Regex("\\s+"), " ")
    private fun trackKey(artist: String, title: String): String =
        "${norm(artist).ifBlank { "unknown artist" }}|${norm(title)}"
    private fun date(milliseconds: Long) = Instant.ofEpochMilli(milliseconds).atZone(ZoneId.systemDefault()).toLocalDate().toString()

    private fun day(milliseconds: Long): JSONObject {
        val days = root.optJSONObject("days") ?: JSONObject().also { root.put("days", it) }
        val key = date(milliseconds)
        return days.optJSONObject(key) ?: JSONObject().also { days.put(key, it) }
    }

    private fun trackEntry(day: JSONObject, track: MusicTrack): JSONObject {
        val tracks = day.optJSONObject("tracks") ?: JSONObject().also { day.put("tracks", it) }
        val key = trackKey(track.artist, track.title)
        return tracks.optJSONObject(key) ?: JSONObject().also { tracks.put(key, it) }
    }

    private fun addPlay(track: MusicTrack, wall: Long) {
        val data = day(wall)
        data.put("plays", data.optInt("plays") + 1)
        val artistKey = norm(track.artist)
        val artists = data.optJSONObject("artists") ?: JSONObject().also { data.put("artists", it) }
        val artist = artists.optJSONObject(artistKey) ?: JSONObject().also { artists.put(artistKey, it) }
        artist.put("name", track.artist).put("plays", artist.optInt("plays") + 1)
        val item = trackEntry(data, track)
        item.put("title", track.title).put("artist", track.artist)
            .put("plays", item.optInt("plays") + 1)
            .put("lastPlayedAt", wall)
    }

    private fun addTime(track: MusicTrack, milliseconds: Long, wall: Long) {
        val data = day(wall)
        data.put("time", data.optLong("time") + milliseconds)
        val artistKey = norm(track.artist)
        val artists = data.optJSONObject("artists") ?: JSONObject().also { data.put("artists", it) }
        val artist = artists.optJSONObject(artistKey) ?: JSONObject().also { artists.put(artistKey, it) }
        artist.put("name", track.artist).put("time", artist.optLong("time") + milliseconds)
        val localHour = Instant.ofEpochMilli(wall).atZone(ZoneId.systemDefault()).hour
        val hours = data.optJSONArray("hours") ?: org.json.JSONArray().also { array ->
            repeat(24) { array.put(0L) }
            data.put("hours", array)
        }
        hours.put(localHour, hours.optLong(localHour) + milliseconds)
        val appName = statisticsAppName(track.packageName.ifBlank { track.sourceAppName }, track.sourceAppName)
        val apps = data.optJSONObject("apps") ?: JSONObject().also { data.put("apps", it) }
        apps.put(appName, apps.optLong(appName) + milliseconds)
        val item = trackEntry(data, track)
        item.put("title", track.title).put("artist", track.artist).put("time", item.optLong("time") + milliseconds)
    }

    private fun refresh() { flow.value = build("all") }

    private fun build(period: String, selectedDate: String? = null): StatsSnapshot {
        val today = LocalDate.now()
        // Periods follow calendar boundaries, not rolling 7/30/365-day windows.
        // The all-time view always aggregates the complete stored history.
        val from = when (period) {
            "day" -> today
            "week" -> today.with(java.time.DayOfWeek.MONDAY)
            "month" -> today.withDayOfMonth(1)
            "year" -> today.withDayOfYear(1)
            else -> LocalDate.MIN
        }
        val artists = linkedMapOf<String, MutableList<Any>>()
        val tracks = linkedMapOf<String, MutableList<Any>>()
        val apps = linkedMapOf<String, Long>()
        val days = mutableListOf<DayStat>()
        var total = 0L
        var plays = 0
        val dailyData = root.optJSONObject("days") ?: JSONObject()
        val dayKeys = dailyData.keys()
        while (dayKeys.hasNext()) {
            val dateKey = dayKeys.next()
            val parsedDate = runCatching { LocalDate.parse(dateKey) }.getOrNull() ?: continue
            if (parsedDate < from || parsedDate > today) continue
            if (selectedDate != null && dateKey != selectedDate) continue
            val data = dailyData.optJSONObject(dateKey) ?: continue
            val time = data.optLong("time")
            val playCount = data.optInt("plays")
            days += DayStat(dateKey, time, playCount)
            total += time
            plays += playCount

            val dailyArtists = data.optJSONObject("artists") ?: JSONObject()
            val artistKeys = dailyArtists.keys()
            while (artistKeys.hasNext()) {
                val key = artistKeys.next()
                val artist = dailyArtists.optJSONObject(key) ?: continue
                val row = artists.getOrPut(key) { mutableListOf(artist.optString("name"), 0L, 0) }
                row[1] = (row[1] as Long) + artist.optLong("time")
                row[2] = (row[2] as Int) + artist.optInt("plays")
            }

            val dailyTracks = data.optJSONObject("tracks") ?: JSONObject()
            val trackKeys = dailyTracks.keys()
            while (trackKeys.hasNext()) {
                val key = trackKeys.next()
                val track = dailyTracks.optJSONObject(key) ?: continue
                val row = tracks.getOrPut(key) { mutableListOf(track.optString("title"), track.optString("artist"), 0L, 0) }
                row[2] = (row[2] as Long) + track.optLong("time")
                row[3] = (row[3] as Int) + track.optInt("plays")
            }

            val dailyApps = data.optJSONObject("apps") ?: JSONObject()
            val appKeys = dailyApps.keys()
            while (appKeys.hasNext()) {
                val key = appKeys.next()
                val displayName = statisticsAppName(key, key)
                if (isExcludedStatisticsLabel(displayName) || isExcludedStatisticsLabel(key)) continue
                apps[displayName] = (apps[displayName] ?: 0L) + dailyApps.optLong(key)
            }
        }

        // Older history entries may contain download-site suffixes. Clean at
        // read time as well, so previously saved records never leak them into UI.
        val trackStats = tracks.values.mapNotNull {
            val title = TrackMetadataSanitizer.cleanTitle(it[0] as String)
            if (title.isBlank()) null else TrackStat(
                title,
                TrackMetadataSanitizer.cleanArtist(it[1] as String),
                it[2] as Long,
                it[3] as Int
            )
        }
        val artistStats = artists.values.mapNotNull {
            val name = TrackMetadataSanitizer.cleanArtist(it[0] as String)
            if (name.isBlank()) null else ArtistStat(name, it[1] as Long, it[2] as Int)
        }.sortedByDescending { it.timeMs }
        return StatsSnapshot(
            timeMs = total, plays = plays,
            // Count distinct valid compositions, not play events or app sessions.
            // Track keys deliberately exclude the source app so the same song
            // listened to in different players is counted only once.
            tracks = tracks.keys.count { it.substringAfter("|", "").isNotBlank() },
            artists = artistStats,
            topTracksByTime = trackStats.filter { it.timeMs > 0L }.sortedByDescending { it.timeMs }.take(10),
            topTracksByPlays = trackStats.filter { it.plays > 0 }.sortedByDescending { it.plays }.take(10),
            apps = apps.filterValues { it > 0L },
            days = days.sortedBy { it.date }
        )
    }
}
