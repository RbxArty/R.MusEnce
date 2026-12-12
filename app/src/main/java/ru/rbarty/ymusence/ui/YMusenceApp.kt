package ru.rbarty.ymusence.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val Night = Color(0xFF090711)
private val Violet = Color(0xFF8B5CF6)
private val Muted = Color(0xFFA8A2B8)

@Composable
fun YMusenceApp() {
    Surface(Modifier.fillMaxSize(), color = Night) {
        Column(
            Modifier.fillMaxSize()
                .background(Brush.verticalGradient(listOf(Color(0xFF171027), Night, Color(0xFF0D0A18))))
                .padding(horizontal = 22.dp, vertical = 28.dp),
            verticalArrangement = Arrangement.spacedBy(22.dp)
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
                Text("DISCORD CONNECTION", color = Muted, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.background(Color(0xFF40305D), CircleShape).padding(12.dp)) {
                        Text("◈", color = Color(0xFFD8C7FF), fontSize = 22.sp)
                    }
                    Column(Modifier.weight(1f).padding(start = 13.dp)) {
                        Text("Not connected", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                        Text("Connect Discord to publish your presence", color = Muted, fontSize = 11.sp)
                    }
                }
                Spacer(Modifier.height(18.dp))
                Text("Connection setup will be added after the supported Discord integration flow is confirmed.",
                    color = Color(0xFFC8C0D7), fontSize = 11.sp, lineHeight = 16.sp)
            }
            Text("WORKSPACE", color = Muted, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
            FeatureCard("Music presence", "Show what you are listening to", "♫", "MEDIA")
            FeatureCard("Custom presence", "Build your own Rich Presence", "✦", "EDITOR")
            FeatureCard("Automation", "Create rules and scheduled changes", "⌁", "RULES")
            Spacer(Modifier.weight(1f))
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
