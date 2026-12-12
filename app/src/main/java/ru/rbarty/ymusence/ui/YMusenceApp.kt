package ru.rbarty.ymusence.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ru.rbarty.ymusence.R
import ru.rbarty.ymusence.media.MusicSessionState

private val Night = Color(0xFF090711)
private val Violet = Color(0xFF8B5CF6)
private val Muted = Color(0xFFA8A2B8)

@Composable
fun YMusenceApp(
    listenerAccess: Boolean,
    onOpenNotificationSettings: () -> Unit
) {
    val track by MusicSessionState.track.collectAsState()
    Surface(Modifier.fillMaxSize(), color = Night) {
        Column(
            Modifier.fillMaxSize()
                .background(Brush.verticalGradient(listOf(Color(0xFF171027), Night, Color(0xFF0D0A18))))
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 22.dp, vertical = 28.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween) {
                Column {
                    Text("Y.musence", color = Color.White, fontSize = 27.sp, fontWeight = FontWeight.Bold)
                    Text("Your presence. Your atmosphere.", color = Muted, fontSize = 12.sp)
                }
                Box(Modifier.background(Violet.copy(alpha = 0.16f), CircleShape)
                    .border(1.dp, Violet.copy(alpha = 0.45f), CircleShape)
                    .padding(horizontal = 13.dp, vertical = 8.dp)) {
                    Text("BETA", color = Color(0xFFC9B5FF), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
            }

            Column(Modifier.fillMaxWidth()
                .background(Brush.linearGradient(listOf(Color(0xFF30204E), Color(0xFF191329), Color(0xFF21152D))), RoundedCornerShape(26.dp))
                .border(1.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(26.dp))
                .padding(20.dp)) {
                Text(stringResource(R.string.music_access_title).uppercase(), color = Muted, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
                Spacer(Modifier.height(10.dp))
                Text(
                    stringResource(if (listenerAccess) R.string.music_access_enabled else R.string.music_access_disabled),
                    color = if (listenerAccess) Color(0xFFB8F2D0) else Color(0xFFFFC58C),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(6.dp))
                Text(stringResource(R.string.music_access_description), color = Color(0xFFC8C0D7), fontSize = 11.sp, lineHeight = 16.sp)
                Spacer(Modifier.height(14.dp))
                Button(
                    onClick = onOpenNotificationSettings,
                    colors = ButtonDefaults.buttonColors(containerColor = Violet),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(stringResource(R.string.grant_access), color = Color.White)
                }
            }

            Column(Modifier.fillMaxWidth()
                .background(Color.White.copy(alpha = 0.045f), RoundedCornerShape(22.dp))
                .border(1.dp, Color.White.copy(alpha = 0.075f), RoundedCornerShape(22.dp))
                .padding(18.dp)) {
                Text(stringResource(R.string.now_playing).uppercase(), color = Muted, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
                Spacer(Modifier.height(12.dp))
                if (!listenerAccess || track == null) {
                    Text(stringResource(R.string.nothing_playing), color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                } else {
                    Text(track?.title?.ifBlank { "Unknown track" } ?: "", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    Text(track?.artist?.ifBlank { "Unknown artist" } ?: "", color = Muted, fontSize = 13.sp)
                    if (!track?.album.isNullOrBlank()) {
                        Text(track?.album.orEmpty(), color = Muted, fontSize = 11.sp)
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        stringResource(if (track?.isPlaying == true) R.string.playing else R.string.paused),
                        color = Color(0xFFC9B5FF),
                        fontSize = 11.sp
                    )
                }
            }

            Text("WORKSPACE", color = Muted, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
            FeatureCard("Music presence", "Read the active track from Android media sessions", "♫", "MEDIA")
            FeatureCard("Custom presence", "Build your own Rich Presence", "✦", "EDITOR")
            FeatureCard("Automation", "Create rules and scheduled changes", "⌁", "RULES")

            Text("Discord publishing is a separate integration and is not connected yet.",
                Modifier.align(Alignment.CenterHorizontally), color = Color(0xFF8C849B), fontSize = 10.sp)
            Text("Y.musence  •  v0.1.0  •  Android 14+",
                Modifier.align(Alignment.CenterHorizontally), color = Color(0xFF716A80), fontSize = 10.sp)
        }
    }
}

@Composable
private fun FeatureCard(title: String, description: String, symbol: String, tag: String) {
    Row(Modifier.fillMaxWidth()
        .background(Color.White.copy(alpha = 0.045f), RoundedCornerShape(20.dp))
        .border(1.dp, Color.White.copy(alpha = 0.075f), RoundedCornerShape(20.dp))
        .padding(17.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.background(Violet.copy(alpha = 0.17f), RoundedCornerShape(15.dp)).padding(13.dp)) {
            Text(symbol, color = Color(0xFFD5C2FF), fontSize = 22.sp)
        }
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            Text(title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(3.dp))
            Text(description, color = Muted, fontSize = 11.sp)
        }
        Text(tag, color = Color(0xFFBDA4F8), fontSize = 9.sp, fontWeight = FontWeight.Bold)
    }
}
