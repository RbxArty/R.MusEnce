package ru.rbarty.ymusence.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application

private val Background = Color(0xFF090711)
private val Panel = Color(0xFF171020)
private val Muted = Color(0xFFAAA0B8)
private val Accent = Brush.linearGradient(listOf(Color(0xFF7C3AED), Color(0xFFE040B8), Color(0xFFE43D55)))

fun main() = application {
    Window(onCloseRequest = ::exitApplication, title = "Y.MusEnce") {
        MaterialTheme(colorScheme = darkColorScheme(
            background = Background, surface = Panel, primary = Color(0xFFD58AFF),
            onBackground = Color.White, onSurface = Color.White
        )) {
            DesktopApp()
        }
    }
}

@Composable
private fun DesktopApp() {
    var page by remember { mutableStateOf("Home") }
    var activity by remember { mutableStateOf("Listening to music") }
    var details by remember { mutableStateOf("Track title") }
    var state by remember { mutableStateOf("Artist name") }
    Row(Modifier.fillMaxSize().background(Background)) {
        Column(
            Modifier.width(238.dp).fillMaxHeight().background(Color(0xFF100B19)).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Y.MusEnce", fontSize = 25.sp, fontWeight = FontWeight.Black,
                modifier = Modifier.padding(vertical = 12.dp))
            Text("MUSIC • PRESENCE", color = Muted, fontSize = 10.sp, letterSpacing = 2.sp)
            Spacer(Modifier.height(18.dp))
            listOf("Home", "Profiles", "Automation", "Settings").forEach { item ->
                NavigationItem(item, page == item) { page = item }
            }
            Spacer(Modifier.weight(1f))
            Text("DESKTOP • PREVIEW", color = Color(0xFFD58AFF), fontSize = 10.sp)
            Text("Cloud sync will be connected in a later stage.", color = Muted, fontSize = 11.sp)
        }
        Column(
            Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()).padding(34.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            Text(when(page) {
                "Home" -> "Welcome back"
                "Profiles" -> "Presence editor"
                "Automation" -> "Automation"
                else -> "Settings"
            }, fontSize = 30.sp, fontWeight = FontWeight.Bold)
            Text(when(page) {
                "Home" -> "Your music activity, profiles and automation in one place."
                "Profiles" -> "Edit a local Rich Presence draft."
                "Automation" -> "Desktop automation will be added after the music-source integration."
                else -> "Y.MusEnce desktop preferences."
            }, color = Muted, fontSize = 14.sp)
            when(page) {
                "Home" -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        InfoCard("CURRENT ACTIVITY", "No music detected", Modifier.weight(1f))
                        InfoCard("SYNC", "Not connected", Modifier.weight(1f))
                    }
                    GlassPanel("GET STARTED") {
                        Text("Create a profile or open the editor to prepare your activity.", color = Muted)
                        GradientButton("Open editor") { page = "Profiles" }
                    }
                }
                "Profiles" -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            GlassPanel("ACTIVITY DETAILS") {
                                LabeledField("Activity", activity) { activity = it }
                                LabeledField("Details", details) { details = it }
                                LabeledField("State", state) { state = it }
                                GradientButton("Save draft") { }
                                Text("Draft editor preview only. Discord publishing is not connected.", color = Muted, fontSize = 11.sp)
                            }
                        }
                        Column(Modifier.weight(1f)) {
                            GlassPanel("DISCORD PREVIEW") {
                                Text("Y.MusEnce", color = Color(0xFFD58AFF), fontWeight = FontWeight.Bold)
                                Text(activity, fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
                                Text(details, color = Muted)
                                Text(state, color = Muted)
                                Spacer(Modifier.height(8.dp))
                                Text("00:00 elapsed", color = Muted, fontSize = 11.sp)
                            }
                        }
                    }
                }
                "Automation" -> GlassPanel("COMING NEXT") {
                    Text("Music detection and desktop automation require a platform-specific player integration.", color = Muted)
                }
                else -> GlassPanel("ACCOUNT & CLOUD") {
                    Text("Cloud sync is planned. No account or remote storage is configured yet.", color = Muted)
                }
            }
        }
    }
}

@Composable
private fun NavigationItem(label: String, selected: Boolean, onClick: () -> Unit) {
    Surface(onClick = onClick, color = if (selected) Color(0xFF352044) else Color.Transparent,
        shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
        Text(label, Modifier.padding(horizontal = 14.dp, vertical = 13.dp),
            color = if (selected) Color.White else Muted, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
    }
}

@Composable
private fun InfoCard(label: String, value: String, modifier: Modifier = Modifier) {
    GlassPanel(label, modifier) { Text(value, fontSize = 19.sp, fontWeight = FontWeight.SemiBold) }
}

@Composable
private fun GlassPanel(title: String, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth().background(Panel, RoundedCornerShape(18.dp))
        .border(1.dp, Color(0xFF493257), RoundedCornerShape(18.dp)).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(title, color = Color(0xFFD58AFF), fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.6.sp)
        content()
    }
}

@Composable
private fun LabeledField(label: String, value: String, onValueChange: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, color = Muted, fontSize = 12.sp)
        OutlinedTextField(value, onValueChange, modifier = Modifier.fillMaxWidth(), singleLine = true)
    }
}

@Composable
private fun GradientButton(label: String, onClick: () -> Unit) {
    Button(onClick = onClick, colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF7135A7))) {
        Text(label)
    }
}
