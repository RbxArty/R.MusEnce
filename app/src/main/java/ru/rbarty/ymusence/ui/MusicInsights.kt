package ru.rbarty.ymusence.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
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

@Composable
internal fun ListeningStreakCard() {
    val streak = remember { ListeningStatsStore.listeningStreak() }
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
                val active = ListeningStatsStore.snapshotForDate(date.toString()).timeMs >= 5 * 60 * 1000L
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Box(
                        Modifier.size(27.dp).clip(CircleShape)
                            .background(if (active) MaterialTheme.colorScheme.primary else Foreground.copy(alpha = .07f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(if (active) "✓" else "·", color = if (active) Color.White else Muted, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                    Text(date.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault()), color = Muted, fontSize = 9.sp)
                }
            }
        }
        Text(stringResource(R.string.streak_threshold), color = Muted, fontSize = 10.sp)
    }
}

@Composable
internal fun WrappedHomeCard(onOpen: () -> Unit) {
    val year = LocalDate.now().year
    val snapshot = remember(year) { ListeningStatsStore.wrappedForYear(year) }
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
            Text(stringResource(R.string.wrapped_time_summary, formatWrappedTime(snapshot.timeMs)), color=Color.White, fontSize=11.sp, fontWeight=FontWeight.SemiBold)
            TextButton(onClick=onOpen) { Text(stringResource(R.string.wrapped_open), color=Color.White, fontWeight=FontWeight.Bold) }
        }
    }
}

@Composable
internal fun WrappedStoryScreen(snapshot: YearlyWrappedSnapshot, archived: Boolean = false) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Column(
            Modifier.fillMaxWidth()
                .background(Brush.linearGradient(listOf(Color(0xFF34105E), Color(0xFF751D73), Color(0xFF9B304F))), RoundedCornerShape(24.dp))
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            Text(stringResource(R.string.wrapped_eyebrow, snapshot.year), color=Color.White.copy(alpha=.78f), fontSize=10.sp, fontWeight=FontWeight.Bold)
            Text(stringResource(R.string.wrapped_title), color=Color.White, fontSize=27.sp, fontWeight=FontWeight.Bold)
            Text(stringResource(if (archived) R.string.wrapped_archived_caption else R.string.wrapped_live_caption), color=Color.White.copy(alpha=.82f), fontSize=11.sp)
            Spacer(Modifier.height(6.dp))
            Text(formatWrappedTime(snapshot.timeMs), color=Color.White, fontSize=32.sp, fontWeight=FontWeight.ExtraBold)
            Text(stringResource(R.string.wrapped_total_time), color=Color.White.copy(alpha=.8f), fontSize=11.sp)
        }
        Row(horizontalArrangement=Arrangement.spacedBy(9.dp)) {
            WrappedMetric(stringResource(R.string.wrapped_plays), snapshot.plays.toString(), Modifier.weight(1f))
            WrappedMetric(stringResource(R.string.wrapped_tracks), snapshot.uniqueTracks.toString(), Modifier.weight(1f))
        }
        Row(horizontalArrangement=Arrangement.spacedBy(9.dp)) {
            WrappedMetric(stringResource(R.string.wrapped_artists), snapshot.uniqueArtists.toString(), Modifier.weight(1f))
            WrappedMetric(stringResource(R.string.wrapped_active_days), snapshot.activeDays.toString(), Modifier.weight(1f))
        }
        if (snapshot.topArtists.isNotEmpty()) {
            WrappedSection(stringResource(R.string.wrapped_top_artists)) {
                snapshot.topArtists.take(5).forEachIndexed { index, artist ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment=Alignment.CenterVertically) {
                        Text("${index + 1}", color=MaterialTheme.colorScheme.primary, fontSize=15.sp, fontWeight=FontWeight.Bold, modifier=Modifier.width(27.dp))
                        Text(artist.name, color=Foreground, fontSize=12.sp, modifier=Modifier.weight(1f))
                        Text(formatWrappedTime(artist.timeMs), color=Muted, fontSize=10.sp)
                    }
                }
            }
        }
        if (snapshot.topTracks.isNotEmpty()) {
            WrappedSection(stringResource(R.string.wrapped_top_tracks)) {
                snapshot.topTracks.take(5).forEachIndexed { index, track ->
                    Column(verticalArrangement=Arrangement.spacedBy(2.dp)) {
                        Text("${index + 1}. ${track.title}", color=Foreground, fontSize=12.sp, fontWeight=FontWeight.SemiBold)
                        Text(track.artist, color=Muted, fontSize=10.sp)
                    }
                }
            }
        }
        if (snapshot.timeMs == 0L && snapshot.plays == 0) {
            Text(stringResource(R.string.wrapped_empty), color=Muted, fontSize=12.sp)
        }
    }
}

@Composable
internal fun MyWrappedsScreen(onOpen: (Int) -> Unit) {
    val years = remember { ListeningStatsStore.archivedWrappedYears() }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(stringResource(R.string.wrapped_archive_description), color=Muted, fontSize=12.sp, lineHeight=18.sp)
        if (years.isEmpty()) {
            Text(stringResource(R.string.wrapped_archive_empty), color=Muted, fontSize=12.sp)
        } else {
            years.forEach { year ->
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

@Composable
private fun WrappedMetric(label: String, value: String, modifier: Modifier) {
    Column(modifier.background(Glass, RoundedCornerShape(17.dp)).border(1.dp, standardThemeOutline(), RoundedCornerShape(17.dp)).padding(13.dp), verticalArrangement=Arrangement.spacedBy(5.dp)) {
        Text(label, color=Muted, fontSize=9.sp)
        Text(value, color=Foreground, fontSize=21.sp, fontWeight=FontWeight.Bold)
    }
}

@Composable
private fun WrappedSection(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().background(Glass, RoundedCornerShape(18.dp)).border(1.dp, standardThemeOutline(), RoundedCornerShape(18.dp)).padding(14.dp), verticalArrangement=Arrangement.spacedBy(10.dp)) {
        Text(title, color=Foreground, fontSize=12.sp, fontWeight=FontWeight.Bold)
        content()
    }
}

private fun formatWrappedTime(ms: Long): String {
    val minutes = ms.coerceAtLeast(0L) / 60_000L
    val hours = minutes / 60L
    val rest = minutes % 60L
    return if (hours > 0) "${hours} ч ${rest} мин" else "${minutes} мин"
}
