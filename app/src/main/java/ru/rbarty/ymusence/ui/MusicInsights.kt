package ru.rbarty.ymusence.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ru.rbarty.ymusence.R
import ru.rbarty.ymusence.media.ListeningStatsStore
import ru.rbarty.ymusence.media.YearlyWrappedSnapshot
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt

@Composable
internal fun ListeningStreakCard() {
    HideableUiSection(stringResource(R.string.streak_title), stableKey = "listening_streak") {
    val stats by ListeningStatsStore.snapshot.collectAsState()
    val streak = remember(stats) { ListeningStatsStore.listeningStreak() }
    // The all-time snapshot already contains one row per day. Reuse it instead
    // of rebuilding the entire statistics aggregate seven times during layout.
    val activeDays = remember(stats) {
        stats.days.asSequence()
            .filter { it.timeMs >= 5 * 60 * 1000L }
            .map { it.date }
            .toSet()
    }
    val today = LocalDate.now()
    val days = (6 downTo 0).map { today.minusDays(it.toLong()) }
    Column(
        Modifier.fillMaxWidth()
            .background(Glass, RoundedCornerShape(19.dp))
            .border(1.dp, standardThemeOutline(), RoundedCornerShape(19.dp))
            .padding(15.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(stringResource(R.string.streak_title), color = Foreground, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            Text("🔥", fontSize = 28.sp)
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.streak_current, streak.currentDays), color = Foreground, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Text(stringResource(R.string.streak_best, streak.bestDays), color = Muted, fontSize = 11.sp)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(streak.activeDays.toString(), color = MaterialTheme.colorScheme.primary, fontSize = 21.sp, fontWeight = FontWeight.Bold)
                Text(stringResource(R.string.streak_active_days), color = Muted, fontSize = 9.sp)
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            days.forEach { date ->
                val active = date.toString() in activeDays
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Box(
                        Modifier.size(27.dp).clip(CircleShape)
                            .background(if (active) MaterialTheme.colorScheme.primary else Foreground.copy(alpha = .07f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(if (active) "✓" else "·", color = if (active) MaterialTheme.colorScheme.onPrimary else Muted, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                    Text(date.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault()), color = Muted, fontSize = 9.sp)
                }
            }
        }
        Text(stringResource(R.string.streak_threshold), color = Muted, fontSize = 10.sp)
    }
    }

}

@Composable
internal fun WrappedHomeCard(onOpen: () -> Unit) {
    val year = LocalDate.now().year
    val snapshot = ListeningStatsStore.wrappedForYear(year)
    HideableUiSection(stringResource(R.string.wrapped_title), stableKey = "wrapped_home") {
    Column(
        Modifier.fillMaxWidth()
            .background(Brush.linearGradient(listOf(Color(0xFF34105E), Color(0xFF751D73), Color(0xFF9B304F))), RoundedCornerShape(22.dp))
            .border(1.dp, Color.White.copy(alpha = .18f), RoundedCornerShape(22.dp))
            .padding(17.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        Text(stringResource(R.string.wrapped_eyebrow, year), color=Color.White.copy(alpha=.78f), fontSize=10.sp, fontWeight=FontWeight.Bold)
        Text(stringResource(R.string.wrapped_title), color=Color.White, fontSize=22.sp, fontWeight=FontWeight.Bold)
        Text(stringResource(R.string.wrapped_home_description), color=Color.White.copy(alpha=.84f), fontSize=12.sp, lineHeight=17.sp)
        Row(Modifier.fillMaxWidth(), horizontalArrangement=Arrangement.SpaceBetween, verticalAlignment=Alignment.CenterVertically) {
            Text(stringResource(R.string.wrapped_time_summary, snapshot.timeMs.coerceAtLeast(0L) / 60_000L), color=Color.White, fontSize=11.sp, fontWeight=FontWeight.SemiBold)
            TextButton(onClick=onOpen) { Text(stringResource(R.string.wrapped_open), color=Color.White, fontWeight=FontWeight.Bold) }
        }
    }
    }

}

@Composable
internal fun WrappedStoryScreen(snapshot: YearlyWrappedSnapshot, archived: Boolean = false, onHome: () -> Unit) {
    androidx.compose.runtime.LaunchedEffect(snapshot.year, archived) {
        if (!archived) ListeningStatsStore.saveViewedWrapped(snapshot)
    }
    var page by remember(snapshot.year, archived) { mutableIntStateOf(0) }
    val pageCount = 5
    Column(
        Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            repeat(pageCount) { index ->
                Box(
                    Modifier.weight(1f).height(4.dp).clip(CircleShape)
                        .background(if (index <= page) MaterialTheme.colorScheme.primary else Foreground.copy(alpha = .12f))
                )
            }
        }
        AnimatedContent(
            targetState = page,
            transitionSpec = {
                (slideInHorizontally(animationSpec = tween(320), initialOffsetX = { it / 5 }) + fadeIn(tween(260)))
                    .togetherWith(slideOutHorizontally(animationSpec = tween(240), targetOffsetX = { -it / 6 }) + fadeOut(tween(180)))
            },
            label = "wrapped_story_slide"
        ) { slide ->
            when (slide) {
                0 -> Column(
                    Modifier.fillMaxWidth()
                        .background(Brush.linearGradient(listOf(Color(0xFF34105E), Color(0xFF751D73), Color(0xFF9B304F))), RoundedCornerShape(24.dp))
                        .padding(22.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(stringResource(R.string.wrapped_eyebrow, snapshot.year), color=Color.White.copy(alpha=.78f), fontSize=10.sp, fontWeight=FontWeight.Bold)
                    Text(stringResource(R.string.wrapped_title), color=Color.White, fontSize=29.sp, fontWeight=FontWeight.Bold)
                    Text(stringResource(if (archived) R.string.wrapped_archived_caption else R.string.wrapped_live_caption), color=Color.White.copy(alpha=.82f), fontSize=11.sp)
                    Spacer(Modifier.height(8.dp))
                    Text(stringResource(R.string.wrapped_total_minutes, snapshot.timeMs.coerceAtLeast(0L) / 60_000L), color=Color.White, fontSize=32.sp, fontWeight=FontWeight.ExtraBold)
                    if (snapshot.timeMs > 0L) {
                        WrappedOnlineFact(snapshot.year, snapshot.timeMs)
                    }
                }
                1 -> Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    WrappedMetric("plays", stringResource(R.string.wrapped_plays), snapshot.plays.toString(), Modifier.fillMaxWidth())
                    Row(horizontalArrangement=Arrangement.spacedBy(9.dp)) {
                        WrappedMetric("tracks", stringResource(R.string.wrapped_tracks), snapshot.uniqueTracks.toString(), Modifier.weight(1f))
                        WrappedMetric("artists", stringResource(R.string.wrapped_artists), snapshot.uniqueArtists.toString(), Modifier.weight(1f))
                    }
                    WrappedMetric("active_days", stringResource(R.string.wrapped_active_days), snapshot.activeDays.toString(), Modifier.fillMaxWidth())
                }
                2 -> WrappedActivitySection(snapshot.activityByHour)
                3 -> WrappedSection("top_artists", stringResource(R.string.wrapped_top_artists)) {
                    if (snapshot.topArtists.isEmpty()) Text(stringResource(R.string.wrapped_empty), color=Muted, fontSize=12.sp)
                    snapshot.topArtists.take(5).forEachIndexed { index, artist ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment=Alignment.CenterVertically) {
                            Text("${index + 1}", color=MaterialTheme.colorScheme.primary, fontSize=15.sp, fontWeight=FontWeight.Bold, modifier=Modifier.width(27.dp))
                            Text(artist.name, color=Foreground, fontSize=12.sp, modifier=Modifier.weight(1f))
                            Text(formatWrappedTime(artist.timeMs), color=Muted, fontSize=10.sp)
                        }
                    }
                }
                else -> WrappedSection("top_tracks", stringResource(R.string.wrapped_top_tracks)) {
                    if (snapshot.topTracks.isEmpty()) Text(stringResource(R.string.wrapped_empty), color=Muted, fontSize=12.sp)
                    snapshot.topTracks.take(5).forEachIndexed { index, track ->
                        Column(verticalArrangement=Arrangement.spacedBy(2.dp)) {
                            Text("${index + 1}. ${track.title}", color=Foreground, fontSize=12.sp, fontWeight=FontWeight.SemiBold)
                            Text(track.artist, color=Muted, fontSize=10.sp)
                        }
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment=Alignment.CenterVertically, horizontalArrangement=Arrangement.SpaceBetween) {
            TextButton(onClick = { page = (page - 1).coerceAtLeast(0) }, enabled = page > 0) {
                Text(stringResource(R.string.wrapped_previous))
            }
            Text("${page + 1}/$pageCount", color=Muted, fontSize=11.sp, fontWeight=FontWeight.SemiBold)
            TextButton(onClick = { if (page == pageCount - 1) onHome() else page++ }) {
                Text(stringResource(if (page == pageCount - 1) R.string.wrapped_go_home else R.string.wrapped_next))
            }
        }
    }
}

@Composable
internal fun MyWrappedsScreen(refreshKey: Int = 0, onOpen: (Int) -> Unit) {
    val years = remember(refreshKey) { ListeningStatsStore.archivedWrappedYears() }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(stringResource(R.string.wrapped_archive_description), color=Muted, fontSize=12.sp, lineHeight=18.sp)
        if (years.isEmpty()) {
            Text(stringResource(R.string.wrapped_archive_empty), color=Muted, fontSize=12.sp)
        } else {
            years.forEach { year ->
                HideableUiSection("Wrapped $year", stableKey = "wrapped_archive_$year") {
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                        .background(Glass).border(1.dp, standardThemeOutline(), RoundedCornerShape(16.dp))
                        .padding(horizontal=14.dp, vertical=13.dp),
                    verticalAlignment=Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Music Wrapped $year", color=Foreground, fontSize=14.sp, fontWeight=FontWeight.Bold)
                        Text(stringResource(R.string.wrapped_archive_item_caption), color=Muted, fontSize=10.sp)
                    }
                    TextButton(onClick={onOpen(year)}) { Text(stringResource(R.string.wrapped_open), color=AccentText) }
                }
                }
            }
        }
    }
}

@Composable
private fun WrappedActivitySection(activityByHour: List<Long>) {
    val periods = listOf(
        stringResource(R.string.wrapped_activity_night) to (0..5),
        stringResource(R.string.wrapped_activity_morning) to (6..11),
        stringResource(R.string.wrapped_activity_day) to (12..17),
        stringResource(R.string.wrapped_activity_evening) to (18..23)
    )
    val totals = periods.map { (_, hours) -> hours.sumOf { activityByHour.getOrElse(it) { 0L } } }
    val total = totals.sum()
    WrappedSection("activity_by_hour", stringResource(R.string.wrapped_activity_title)) {
        if (total <= 0L) {
            Text(stringResource(R.string.wrapped_activity_empty), color=Muted, fontSize=11.sp)
        } else {
            val peakIndex = totals.indices.maxByOrNull { totals[it] } ?: 0
            val peakPercent = (totals[peakIndex] * 100L / total).toInt()
            Text(
                stringResource(R.string.wrapped_activity_peak, periods[peakIndex].first, peakPercent),
                color=Foreground,
                fontSize=12.sp,
                fontWeight=FontWeight.SemiBold
            )
            periods.forEachIndexed { index, (label, _) ->
                val percent = (totals[index] * 100L / total).toInt()
                Column(verticalArrangement=Arrangement.spacedBy(4.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement=Arrangement.SpaceBetween) {
                        Text(label, color=Muted, fontSize=10.sp)
                        Text("$percent%", color=Foreground, fontSize=10.sp, fontWeight=FontWeight.SemiBold)
                    }
                    Box(Modifier.fillMaxWidth().height(7.dp).clip(CircleShape).background(Foreground.copy(alpha=.08f))) {
                        Box(
                            Modifier.fillMaxWidth(percent / 100f).height(7.dp)
                                .clip(CircleShape).background(MaterialTheme.colorScheme.primary)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WrappedMetric(id: String, label: String, value: String, modifier: Modifier) {
    HideableUiSection(label, modifier, "wrapped_metric_$id") {
        Column(Modifier.fillMaxWidth().background(Glass, RoundedCornerShape(17.dp)).border(1.dp, standardThemeOutline(), RoundedCornerShape(17.dp)).padding(13.dp), verticalArrangement=Arrangement.spacedBy(5.dp)) {
            Text(label, color=Muted, fontSize=9.sp)
            Text(value, color=Foreground, fontSize=21.sp, fontWeight=FontWeight.Bold)
        }
    }
}

@Composable
private fun WrappedSection(id: String, title: String, content: @Composable ColumnScope.() -> Unit) {
    HideableUiSection(title, stableKey = "wrapped_section_" + id) {
        Column(Modifier.fillMaxWidth().background(Glass, RoundedCornerShape(18.dp)).border(1.dp, standardThemeOutline(), RoundedCornerShape(18.dp)).padding(14.dp), verticalArrangement=Arrangement.spacedBy(10.dp)) {
            Text(title, color=Foreground, fontSize=12.sp, fontWeight=FontWeight.Bold)
            content()
        }
    }
}

private fun formatWrappedTime(ms: Long): String {
    val minutes = ms.coerceAtLeast(0L) / 60_000L
    val hours = minutes / 60L
    val rest = minutes % 60L
    return if (hours > 0) "${hours} ч ${rest} мин" else "${minutes} мин"
}

@Composable
private fun WrappedOnlineFact(year: Int, timeMs: Long) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val locale = Locale.getDefault()
    val language = if (locale.language == "ru") "ru" else "en"
    val prefs = remember(context) { context.getSharedPreferences("wrapped_facts", 0) }
    val key = "duration_fact_v2_${year}_${timeMs / 60000}_$language"
    var factJson by remember(key) {
        androidx.compose.runtime.mutableStateOf(prefs.getString(key, null))
    }
    androidx.compose.runtime.LaunchedEffect(key) {
        if (factJson == null && timeMs > 0L) {
            val downloaded = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                // Read actual runtime quantities from Wikidata, rather than unrelated articles.
                val candidates = listOf("Q25188", "Q180098", "Q16538", "Q24871",
                    "Q44578", "Q48318", "Q405", "Q308", "Q313", "Q111", "Q2")
                var connection: java.net.HttpURLConnection? = null
                try {
                    val ids = candidates.joinToString("%7C")
                    connection = (java.net.URL("https://www.wikidata.org/w/api.php?action=wbgetentities&ids=$ids&props=labels%7Cclaims&languages=$language%7Cen&format=json")
                        .openConnection() as java.net.HttpURLConnection).apply {
                        connectTimeout = 9000
                        readTimeout = 9000
                        setRequestProperty("User-Agent", "R.MusEnce/0.12 (Android app)")
                    }
                    val entities = org.json.JSONObject(connection.inputStream.bufferedReader().use { it.readText() }).getJSONObject("entities")
                    val facts = mutableListOf<org.json.JSONObject>()
                    for (id in candidates) {
                        val entity = entities.optJSONObject(id) ?: continue
                        val labels = entity.optJSONObject("labels") ?: continue
                        val title = (labels.optJSONObject(language) ?: labels.optJSONObject("en"))?.optString("value").orEmpty()
                        if (title.isBlank()) continue
                        val claims = entity.optJSONObject("claims") ?: continue
                        for (property in listOf("P2047", "P2146")) {
                            val statements = claims.optJSONArray(property) ?: continue
                            for (i in 0 until statements.length()) {
                                val statement = statements.optJSONObject(i) ?: continue
                                if (statement.optString("rank") == "deprecated") continue
                                val value = statement.optJSONObject("mainsnak")?.optJSONObject("datavalue")?.optJSONObject("value") ?: continue
                                val amount = value.optString("amount").toDoubleOrNull() ?: continue
                                val factor = when (value.optString("unit").substringAfterLast('/')) {
                                    "Q11574" -> 1.0
                                    "Q7727" -> 60.0
                                    "Q25235" -> 3600.0
                                    "Q573" -> 86400.0
                                    "Q577" -> 31557600.0
                                    else -> continue
                                }
                                val seconds = amount * factor
                                val ratio = timeMs / 1000.0 / seconds
                                if (!ratio.isFinite() || ratio < 0.1 || ratio > 10000.0) continue
                                facts.add(org.json.JSONObject().put("title", title).put("ratio", ratio)
                                    .put("property", property).put("id", id))
                                break
                            }
                        }
                    }
                    facts.randomOrNull()?.toString()
                } catch (_: Exception) {
                    null
                } finally {
                    connection?.disconnect()
                }
            }
            if (downloaded != null) {
                prefs.edit().putString(key, downloaded).apply()
                factJson = downloaded
            }
        }
    }
    val fact = remember(factJson) {
        runCatching { factJson?.let { org.json.JSONObject(it) } }.getOrNull()
    }
    val hours = String.format(locale, "%.1f", timeMs.coerceAtLeast(0L) / 3_600_000.0)
    val comparison = if (fact != null) {
        val ratio = String.format(locale, "%.1f", fact.optDouble("ratio"))
        val title = fact.optString("title")
        val orbital = fact.optString("property") == "P2146"
        if (language == "ru") {
            if (orbital) "Твоё время прослушивания — примерно $ratio орбитального периода объекта «$title»."
            else "Твоё время прослушивания — примерно $ratio × продолжительность «$title»."
        } else {
            if (orbital) "Your listening time equals about $ratio orbital periods of $title."
            else "Your listening time equals about $ratio times the duration of $title."
        }
    } else {
        if (language == "ru") "Это $hours ч музыки." else "That's $hours hours of music."
    }
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(comparison, color = Color.White.copy(alpha = .9f), fontSize = 11.sp, lineHeight = 15.sp)
        if (fact != null) {
            Text("Wikidata · " + fact.optString("id"), color = Color.White.copy(alpha = .62f), fontSize = 9.sp)
        }
    }
}
