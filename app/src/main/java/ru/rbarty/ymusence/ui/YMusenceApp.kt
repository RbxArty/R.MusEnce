package ru.rbarty.ymusence.ui

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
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
private fun fieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = Color.White,
    unfocusedTextColor = Color.White,
    focusedBorderColor = Violet,
    unfocusedBorderColor = Color.White.copy(alpha = 0.18f),
    focusedLabelColor = Color(0xFFC9B5FF),
    unfocusedLabelColor = Muted,
    cursorColor = Violet
)

@Composable
fun YMusenceApp(
    listenerAccess: Boolean,
    onOpenNotificationSettings: () -> Unit
) {
    var page by remember { mutableStateOf("home") }
    val track by MusicSessionState.track.collectAsState()
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences("presence_draft", Context.MODE_PRIVATE) }

    var appName by remember { mutableStateOf(prefs.getString("appName", "Y.musence") ?: "Y.musence") }
    var details by remember { mutableStateOf(prefs.getString("details", "Listening to music") ?: "") }
    var state by remember { mutableStateOf(prefs.getString("state", "On repeat") ?: "") }
    var largeImage by remember { mutableStateOf(prefs.getString("largeImage", "ymusence") ?: "") }
    var smallImage by remember { mutableStateOf(prefs.getString("smallImage", "") ?: "") }
    var saved by remember { mutableStateOf(false) }
    var profileName by remember { mutableStateOf("My presence") }
    var profileNames by remember { mutableStateOf<List<String>>(prefs.getStringSet("profiles", emptySet<String>())?.toList()?.sorted() ?: emptyList()) }
    var profilesExpanded by remember { mutableStateOf(false) }

    Surface(Modifier.fillMaxSize(), color = Night) {
        Column(
            Modifier.fillMaxSize()
                .background(Brush.verticalGradient(listOf(Color(0xFF171027), Night, Color(0xFF0D0A18))))
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 22.dp, vertical = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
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

            Row(Modifier.fillMaxWidth().background(Color.White.copy(alpha = 0.05f), RoundedCornerShape(15.dp)).padding(4.dp)) {
                PageButton(stringResource(R.string.home_tab), page == "home", Modifier.weight(1f)) { page = "home" }
                PageButton(stringResource(R.string.editor_tab), page == "editor", Modifier.weight(1f)) { page = "editor" }
            }

            if (page == "home") {
                Column(Modifier.fillMaxWidth()
                    .background(Brush.linearGradient(listOf(Color(0xFF30204E), Color(0xFF191329), Color(0xFF21152D))), RoundedCornerShape(26.dp))
                    .border(1.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(26.dp))
                    .padding(20.dp)) {
                    Text(stringResource(R.string.music_access_title).uppercase(), color = Muted, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
                    Spacer(Modifier.height(10.dp))
                    Text(stringResource(if (listenerAccess) R.string.music_access_enabled else R.string.music_access_disabled),
                        color = if (listenerAccess) Color(0xFFB8F2D0) else Color(0xFFFFC58C), fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(6.dp))
                    Text(stringResource(R.string.music_access_description), color = Color(0xFFC8C0D7), fontSize = 11.sp, lineHeight = 16.sp)
                    Spacer(Modifier.height(14.dp))
                    Button(onClick = onOpenNotificationSettings, colors = ButtonDefaults.buttonColors(containerColor = Violet),
                        shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.grant_access), color = Color.White)
                    }
                }

                Panel(stringResource(R.string.now_playing).uppercase()) {
                    if (!listenerAccess || track == null) {
                        Text(stringResource(R.string.nothing_playing), color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    } else {
                        Text(track?.title?.ifBlank { "Unknown track" } ?: "", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                        Text(track?.artist?.ifBlank { "Unknown artist" } ?: "", color = Muted, fontSize = 13.sp)
                        if (!track?.album.isNullOrBlank()) Text(track?.album.orEmpty(), color = Muted, fontSize = 11.sp)
                        Text(stringResource(if (track?.isPlaying == true) R.string.playing else R.string.paused),
                            color = Color(0xFFC9B5FF), fontSize = 11.sp)
                    }
                }

                Text(stringResource(R.string.workspace).uppercase(), color = Muted, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
                FeatureCard(stringResource(R.string.music_presence), stringResource(R.string.music_presence_desc), "♫", "MEDIA")
                FeatureCard(stringResource(R.string.custom_presence), stringResource(R.string.custom_presence_desc), "✦", "EDITOR")
                FeatureCard(stringResource(R.string.automation), stringResource(R.string.automation_desc), "⌁", "RULES")
            } else {
                Text(stringResource(R.string.editor_title), color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.Bold)
                Text(stringResource(R.string.editor_description), color = Muted, fontSize = 12.sp)
                Panel(stringResource(R.string.presence_preview).uppercase()) {
                    Text(appName.ifBlank { "Application name" }, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Text(stringResource(R.string.playing_status), color = Color(0xFFBDA4F8), fontSize = 10.sp)
                    Spacer(Modifier.height(7.dp))
                    Text(details.ifBlank { stringResource(R.string.details_placeholder) }, color = Color.White, fontSize = 13.sp)
                    Text(state.ifBlank { stringResource(R.string.state_placeholder) }, color = Muted, fontSize = 12.sp)
                    Spacer(Modifier.height(9.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ImageKeyPreview(largeImage.ifBlank { "LARGE" })
                        if (smallImage.isNotBlank()) ImageKeyPreview(smallImage)
                    }
                }

                EditorField(stringResource(R.string.profile_name_field), profileName, { profileName = it; saved = false })
                Box {
                    Button(onClick = { profilesExpanded = true }, colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF30204E)),
                        shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.load_profile), color = Color.White)
                    }
                    DropdownMenu(expanded = profilesExpanded, onDismissRequest = { profilesExpanded = false }) {
                        if (profileNames.isEmpty()) {
                            DropdownMenuItem(text = { Text(stringResource(R.string.no_profiles)) }, onClick = { profilesExpanded = false })
                        } else {
                            profileNames.forEach { name ->
                                DropdownMenuItem(text = { Text(name) }, onClick = {
                                    val json = prefs.getString("profile:" + name, null)
                                    if (json != null) {
                                        val data = org.json.JSONObject(json)
                                        profileName = name
                                        appName = data.optString("appName", "Y.musence")
                                        details = data.optString("details", "")
                                        state = data.optString("state", "")
                                        largeImage = data.optString("largeImage", "")
                                        smallImage = data.optString("smallImage", "")
                                        saved = true
                                    }
                                    profilesExpanded = false
                                })
                            }
                        }
                    }
                }
                EditorField(stringResource(R.string.app_name_field), appName, { appName = it; saved = false })
                EditorField(stringResource(R.string.details_field), details, { details = it; saved = false })
                EditorField(stringResource(R.string.state_field), state, { state = it; saved = false })
                EditorField(stringResource(R.string.large_image_field), largeImage, { largeImage = it; saved = false })
                EditorField(stringResource(R.string.small_image_field), smallImage, { smallImage = it; saved = false })

                Button(
                    onClick = {
                        prefs.edit().putString("appName", appName).putString("details", details)
                            .putString("state", state).putString("largeImage", largeImage)
                            .putString("smallImage", smallImage).apply()
                        saved = true
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Violet),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) { Text(stringResource(if (saved) R.string.draft_saved else R.string.save_draft), color = Color.White) }
                Button(
                    onClick = {
                        val safeName = profileName.trim().ifBlank { "My presence" }
                        val data = org.json.JSONObject().put("appName", appName).put("details", details)
                            .put("state", state).put("largeImage", largeImage).put("smallImage", smallImage)
                        val updated = (profileNames + safeName).distinct().sorted()
                        prefs.edit().putString("profile:" + safeName, data.toString())
                            .putStringSet("profiles", updated.toSet()).apply()
                        profileName = safeName
                        profileNames = updated
                        saved = true
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF49316F)),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) { Text(stringResource(R.string.save_profile), color = Color.White) }
                Text(stringResource(R.string.editor_local_note), color = Muted, fontSize = 10.sp)
            }

            Text("Discord publishing is not connected yet.", Modifier.align(Alignment.CenterHorizontally),
                color = Color(0xFF8C849B), fontSize = 10.sp)
            Text("Y.musence  •  v0.1.0  •  Android 14+", Modifier.align(Alignment.CenterHorizontally),
                color = Color(0xFF716A80), fontSize = 10.sp)
        }
    }
}

@Composable
private fun PageButton(label: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Button(onClick = onClick, modifier = modifier, shape = RoundedCornerShape(12.dp),
        colors = ButtonDefaults.buttonColors(containerColor = if (selected) Violet else Color.Transparent)) {
        Text(label, color = Color.White, fontSize = 12.sp)
    }
}

@Composable
private fun Panel(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().background(Color.White.copy(alpha = 0.045f), RoundedCornerShape(22.dp))
        .border(1.dp, Color.White.copy(alpha = 0.075f), RoundedCornerShape(22.dp)).padding(18.dp)) {
        Text(title, color = Muted, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
        Spacer(Modifier.height(12.dp))
        content()
    }
}

@Composable
private fun EditorField(label: String, value: String, onValueChange: (String) -> Unit) {
    OutlinedTextField(value = value, onValueChange = onValueChange, label = { Text(label) },
        modifier = Modifier.fillMaxWidth(), singleLine = true, shape = RoundedCornerShape(14.dp), colors = fieldColors())
}

@Composable
private fun ImageKeyPreview(value: String) {
    Box(Modifier.size(58.dp).background(Violet.copy(alpha = 0.2f), RoundedCornerShape(12.dp))
        .border(1.dp, Violet.copy(alpha = 0.35f), RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
        Text(value.take(7), color = Color(0xFFD5C2FF), fontSize = 9.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun FeatureCard(title: String, description: String, symbol: String, tag: String) {
    Row(Modifier.fillMaxWidth().background(Color.White.copy(alpha = 0.045f), RoundedCornerShape(20.dp))
        .border(1.dp, Color.White.copy(alpha = 0.075f), RoundedCornerShape(20.dp)).padding(17.dp),
        verticalAlignment = Alignment.CenterVertically) {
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
