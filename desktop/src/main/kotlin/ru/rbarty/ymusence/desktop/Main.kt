package ru.rbarty.ymusence.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import ru.rbarty.ymusence.shared.PresenceMapper
import ru.rbarty.ymusence.shared.PresenceTrack
import ru.rbarty.ymusence.shared.DeviceSyncClient
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.util.UUID
import java.awt.Desktop
import java.net.URI
import java.util.prefs.Preferences
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application

private val LocalDesktopAppearance = compositionLocalOf { "cosmic" }
private val Violet = Color(0xFF842BFF)
private val Magenta = Color(0xFFE000B8)
private val Red = Color(0xFFFF244D)
private fun cosmicGradient() = Brush.linearGradient(listOf(Violet, Magenta, Red))
private fun cosmicPanelGradient() = Brush.linearGradient(listOf(Color(0xCC30104F), Color(0xCC171024), Color(0xCC4A1238)))
private val Background: Color @Composable get() = MaterialTheme.colorScheme.background
private val Panel: Color @Composable get() = MaterialTheme.colorScheme.surface
private val Muted: Color @Composable get() = MaterialTheme.colorScheme.onSurfaceVariant
private val AccentPalette = listOf(0xFF7135C8L, 0xFF2563EBL, 0xFF0891B2L, 0xFF0F8A63L, 0xFF946200L, 0xFFDC4B24L, 0xFFCF3348L, 0xFFCA3185L)

private val AppVersion = System.getProperty("rmusence.version", "Beta v0.12.0")
private const val DiscordApplicationId = "1581426478522966089"

fun main() = application {
    Window(onCloseRequest = ::exitApplication, title = "R.MusEnce $AppVersion") {
        DesktopApp()
    }
}

@Composable
private fun DesktopApp() {
    val appearancePrefs = remember { Preferences.userNodeForPackage(DesktopDeviceTokenStore::class.java).node("appearance") }
    var selectedTheme by remember {
        mutableStateOf(
            appearancePrefs.get("theme", "system")
                .takeIf { it == "system" || it == "light" || it == "dark" || it == "cosmic" }
                ?: "system"
        )
    }
    var lightAccent by remember { mutableLongStateOf(appearancePrefs.getLong("lightAccent", 0xFF7135C8L)) }
    var darkAccent by remember { mutableLongStateOf(appearancePrefs.getLong("darkAccent", 0xFFB38AFFL)) }
    val effectiveTheme = if (selectedTheme == "system") {
        if (androidx.compose.foundation.isSystemInDarkTheme()) "dark" else "light"
    } else selectedTheme
    val selectedAccent = if (effectiveTheme == "light") lightAccent else darkAccent
    val accent = Color(selectedAccent)
    val scheme = if (effectiveTheme == "light") lightColorScheme(
        primary = accent, onPrimary = Color.White, primaryContainer = accent.copy(alpha = 0.16f),
        onPrimaryContainer = accent, secondary = accent, onSecondary = Color.White,
        background = Color(0xFFF7F7F8), surface = Color.White, onBackground = Color(0xFF19191B),
        onSurface = Color(0xFF19191B), onSurfaceVariant = Color(0xFF66666B)
    ) else darkColorScheme(
        primary = if (effectiveTheme == "cosmic") Color(0xFFB65CFF) else accent,
        onPrimary = Color.White,
        primaryContainer = if (effectiveTheme == "cosmic") Color(0xFF42136F) else accent.copy(alpha = 0.28f),
        onPrimaryContainer = if (effectiveTheme == "cosmic") Color(0xFFF2DFFF) else accent,
        secondary = if (effectiveTheme == "cosmic") Color(0xFFE000B8) else accent,
        onSecondary = Color.White,
        tertiary = if (effectiveTheme == "cosmic") Color(0xFFFF244D) else accent,
        background = if (effectiveTheme == "cosmic") Color(0xFF07040F) else Color(0xFF090711),
        surface = if (effectiveTheme == "cosmic") Color(0xFF171024) else Color(0xFF171020),
        surfaceVariant = if (effectiveTheme == "cosmic") Color(0xFF2A1739) else Color(0xFF211A2B),
        onBackground = Color.White, onSurface = Color.White,
        onSurfaceVariant = if (effectiveTheme == "cosmic") Color(0xFFB9A6D0) else Color(0xFFAAA0B8)
    )
    CompositionLocalProvider(LocalDesktopAppearance provides effectiveTheme) {
      MaterialTheme(colorScheme = scheme) {
        DesktopAppContent(
            selectedTheme,
            { value -> selectedTheme = value; appearancePrefs.put("theme", value) },
            selectedAccent,
            { value ->
                if (effectiveTheme == "light") { lightAccent = value; appearancePrefs.putLong("lightAccent", value) }
                else { darkAccent = value; appearancePrefs.putLong("darkAccent", value) }
            }
        )
      }
    }
}

@Composable
private fun DesktopAppContent(
    selectedTheme: String,
    onThemeChange: (String) -> Unit,
    selectedAccent: Long,
    onAccentChange: (Long) -> Unit
) {
    val editorPrefs = remember { Preferences.userNodeForPackage(DesktopDeviceTokenStore::class.java).node("presence-editor") }
    var legalConsentAccepted by remember { mutableStateOf(editorPrefs.get("legalConsentVersion", "") == "1.1") }
    var acceptPrivacyPolicy by remember { mutableStateOf(false) }
    var acceptTermsOfUse by remember { mutableStateOf(false) }
    fun openLegalDocument(url: String) {
        runCatching { if (Desktop.isDesktopSupported()) Desktop.getDesktop().browse(URI(url)) }
    }
    var page by remember { mutableStateOf("Home") }
    val pageHistory = remember { mutableStateListOf<String>() }
    fun navigateToPage(target: String) {
        if (target == page) return
        if (target == "Home") {
            pageHistory.clear()
            page = "Home"
            return
        }
        val existingIndex = pageHistory.indexOfLast { it == target }
        if (existingIndex >= 0) {
            while (pageHistory.size > existingIndex) pageHistory.removeAt(pageHistory.lastIndex)
        } else {
            pageHistory.add(page)
        }
        page = target
    }
    fun navigateBack() {
        if (pageHistory.isEmpty()) return
        page = pageHistory.removeAt(pageHistory.lastIndex)
        if (page == "Home") pageHistory.clear()
    }
    var activity by remember { mutableStateOf(editorPrefs.get("sourceApp", "Desktop player")) }
    var details by remember { mutableStateOf(editorPrefs.get("details", "Track title")) }
    var state by remember { mutableStateOf(editorPrefs.get("state", "Artist name")) }
    var desktopProfileName by remember { mutableStateOf(editorPrefs.get("profileName", "Desktop presence")) }
    var desktopProfileId by remember {
        mutableStateOf(editorPrefs.get("profileId", UUID.randomUUID().toString()).also { editorPrefs.put("profileId", it) })
    }
    var desktopProfileRevision by remember { mutableLongStateOf(editorPrefs.getLong("profileRevision", 0L)) }
    var syncPayload by remember {
        mutableStateOf(runCatching {
            JsonParser.parseString(editorPrefs.get("syncPayload", """{"profiles":[],"settings":{}}""")).asJsonObject
        }.getOrDefault(JsonObject()))
    }
    var syncedProfileCount by remember { mutableIntStateOf(syncPayload.getAsJsonArray("profiles")?.size() ?: 0) }
    
    var connectionStatus by remember { mutableStateOf("Not connected") }
    var discordPresenceEnabled by remember { mutableStateOf(editorPrefs.getBoolean("discordPresenceEnabled", true)) }
    var currentActivity by remember { mutableStateOf("Waiting for a music player") }
    var busy by remember { mutableStateOf(false) }
    val client = remember { DiscordIpcClient() }
    val mediaMonitor = remember { DesktopMediaMonitor() }
    val syncClient = remember { DeviceSyncClient() }
    val syncPlatform = remember {
        if (System.getProperty("os.name").lowercase().contains("win")) "windows" else "linux"
    }
    var syncToken by remember { mutableStateOf<String?>(null) }
    var syncTokenLoadFinished by remember { mutableStateOf(false) }
    var syncStatus by remember { mutableStateOf("Cloud sync is not connected.") }
    var pairingCode by remember { mutableStateOf("") }
    var pairingInput by remember { mutableStateOf("") }
    var syncRevision by remember { mutableLongStateOf(editorPrefs.getLong("syncRevision", 0L)) }
    var syncBusy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    DisposableEffect(client) { onDispose { client.close() } }
    LaunchedEffect(Unit) {
        syncToken = withContext(Dispatchers.IO) { runCatching { DesktopDeviceTokenStore.load() }.getOrNull() }
        syncTokenLoadFinished = true
    }
    LaunchedEffect(connectionStatus, discordPresenceEnabled, legalConsentAccepted) {
        if (!legalConsentAccepted || !connectionStatus.startsWith("Connected")) return@LaunchedEffect
        if (!discordPresenceEnabled) {
            withContext(Dispatchers.IO) { client.clearActivity() }
            currentActivity = "Automatic Rich Presence is disabled"
            return@LaunchedEffect
        }
        var lastKey: String? = null
        var lastPublishAt = 0L
        var pausedSince: Long? = null
        var missingSince: Long? = null
        while (isActive) {
            try {
                val track = withContext(Dispatchers.IO) { mediaMonitor.poll() }
                val now = System.currentTimeMillis()
                if (track == null) {
                    if (missingSince == null) missingSince = now
                    if (now - (missingSince ?: now) >= 2_000L && lastKey != null) {
                        withContext(Dispatchers.IO) { client.clearActivity() }
                        lastKey = null
                        pausedSince = null
                        currentActivity = "No music player detected"
                    }
                } else {
                    missingSince = null
                    if (track.isPlaying) pausedSince = null
                    else if (pausedSince == null) pausedSince = now
                    if (pausedSince != null && now - (pausedSince ?: now) >= 300_000L) {
                        if (lastKey != "paused-expired") {
                            withContext(Dispatchers.IO) { client.clearActivity() }
                            lastKey = "paused-expired"
                            currentActivity = "Paused for 5 minutes — activity cleared"
                        }
                    } else {
                        val key = listOf(track.packageName, track.title, track.artist, track.isPlaying).joinToString("|")
                        val payload = PresenceMapper.fromTrack(track, now / 1_000L)
                        if (payload != null && (key != lastKey || now - lastPublishAt >= 15_000L)) {
                            withContext(Dispatchers.IO) { client.publish(payload) }
                            lastKey = key
                            lastPublishAt = now
                            currentActivity = if (track.isPlaying) "Listening to ${track.sourceAppName}: ${track.title}" else "Paused: ${track.title}"
                        }
                    }
                }
            } catch (error: Exception) {
                currentActivity = error.message ?: "Media detection retrying…"
            }
            delay(1_500L)
        }
    }
    fun runDiscordAction(action: suspend () -> String) {
        if (busy) return
        scope.launch {
            busy = true
            connectionStatus = "Connecting…"
            try { connectionStatus = withContext(Dispatchers.IO) { action() } }
            catch (error: Exception) { connectionStatus = error.message ?: "Discord connection failed." }
            finally { busy = false }
        }
    }

    fun runSyncAction(action: suspend () -> String) {
        if (syncBusy) return
        scope.launch {
            syncBusy = true
            try { syncStatus = withContext(Dispatchers.IO) { action() } }
            catch (error: Exception) { syncStatus = error.message ?: "Cloud sync request failed." }
            finally { syncBusy = false }
        }
    }

    fun buildDesktopSyncPayload(base: JsonObject): JsonObject {
        val profiles = base.getAsJsonArray("profiles")?.deepCopy() ?: JsonArray()
        val matchingEntry = profiles.mapNotNull { element ->
            element.takeIf { it.isJsonObject }?.asJsonObject
        }.firstOrNull { item ->
            val itemData = item.getAsJsonObject("data")
            itemData?.get("profileId")?.asString == desktopProfileId ||
                item.get("name")?.asString == desktopProfileName
        }
        val data = matchingEntry?.getAsJsonObject("data")?.deepCopy() ?: JsonObject()
        data.addProperty("profileId", desktopProfileId)
        data.addProperty("schemaVersion", 1)
        data.addProperty("revision", desktopProfileRevision + 1L)
        data.addProperty("updatedAtEpochMs", System.currentTimeMillis())
        data.addProperty("modifiedByDeviceId", "desktop")
        data.addProperty("appName", activity)
        data.addProperty("details", details)
        data.addProperty("state", state)
        if (!data.has("largeImage")) data.addProperty("largeImage", "")
        if (!data.has("smallImage")) data.addProperty("smallImage", "")
        val desktopProfile = JsonObject().apply {
            addProperty("name", desktopProfileName)
            add("data", data)
        }
        val merged = JsonArray()
        var replaced = false
        for (index in 0 until profiles.size()) {
            val existing = profiles[index].takeIf { it.isJsonObject }?.asJsonObject ?: continue
            val existingData = existing.getAsJsonObject("data")
            val isCurrent = existingData?.get("profileId")?.asString == desktopProfileId ||
                existing.get("name")?.asString == desktopProfileName
            if (isCurrent) {
                if (!replaced) merged.add(desktopProfile)
                replaced = true
            } else {
                merged.add(existing.deepCopy())
            }
        }
        if (!replaced) merged.add(desktopProfile)
        return JsonObject().apply {
            add("profiles", merged)
            add("settings", (base.getAsJsonObject("settings")?.deepCopy() ?: JsonObject()).apply {
                addProperty("discordPresenceEnabled", discordPresenceEnabled)
            })
            addProperty("activeProfile", base.get("activeProfile")?.takeUnless { it.isJsonNull }?.asString?.takeIf { it.isNotBlank() } ?: desktopProfileName)
        }
    }

    fun applyDesktopSyncSnapshot(
        snapshot: ru.rbarty.ymusence.shared.SyncSnapshot,
        loadActiveProfile: Boolean = false
    ) {
        syncPayload = snapshot.payload
        syncRevision = snapshot.revision
        val profiles = snapshot.payload.getAsJsonArray("profiles")
        syncedProfileCount = profiles?.size() ?: 0
        val sharedSettings = snapshot.payload.getAsJsonObject("settings")
        if (sharedSettings?.has("discordPresenceEnabled") == true) {
            discordPresenceEnabled = sharedSettings.get("discordPresenceEnabled").asBoolean
            editorPrefs.putBoolean("discordPresenceEnabled", discordPresenceEnabled)
        }
        if (loadActiveProfile && profiles != null) {
            val activeName = snapshot.payload.get("activeProfile")?.asString.orEmpty()
            val activeItem = profiles.mapNotNull { element ->
                element.takeIf { it.isJsonObject }?.asJsonObject
            }.firstOrNull { it.get("name")?.asString == activeName }
            val activeData = activeItem?.getAsJsonObject("data")
            if (activeItem != null && activeData != null) {
                desktopProfileName = activeItem.get("name")?.asString ?: desktopProfileName
                desktopProfileId = activeData.get("profileId")?.asString ?: desktopProfileId
                desktopProfileRevision = activeData.get("revision")?.asLong ?: desktopProfileRevision
                activity = activeData.get("appName")?.asString ?: activity
                details = activeData.get("details")?.asString ?: details
                state = activeData.get("state")?.asString ?: state
                editorPrefs.put("profileName", desktopProfileName)
                editorPrefs.put("profileId", desktopProfileId)
                editorPrefs.putLong("profileRevision", desktopProfileRevision)
                editorPrefs.put("sourceApp", activity)
                editorPrefs.put("details", details)
                editorPrefs.put("state", state)
            }
        }
        editorPrefs.put("syncPayload", snapshot.payload.toString())
        editorPrefs.putLong("syncRevision", snapshot.revision)
    }
    LaunchedEffect(syncTokenLoadFinished, legalConsentAccepted) {
        if (!legalConsentAccepted || !syncTokenLoadFinished) return@LaunchedEffect
        val token = syncToken ?: return@LaunchedEffect
        runCatching {
            val snapshot = withContext(Dispatchers.IO) { syncClient.fetchState(token) }
            applyDesktopSyncSnapshot(snapshot)
        }.onFailure { syncStatus = it.message ?: "Could not load cloud data." }
    }
    val cosmic = selectedTheme == "cosmic"
    Row(Modifier.fillMaxSize().background(if (cosmic) Brush.linearGradient(listOf(Color(0xFF07040F), Color(0xFF12091F), Color(0xFF1B0820))) else Brush.linearGradient(listOf(Background, Background)))) {
        Column(
            Modifier.width(238.dp).fillMaxHeight()
                .background(if (cosmic) Brush.linearGradient(listOf(Color(0xFF241039), Color(0xFF170D28), Color(0xFF35102F))) else Brush.linearGradient(listOf(MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.surfaceVariant)))
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("R.MusEnce", fontSize = 25.sp, fontWeight = FontWeight.Black,
                modifier = Modifier.padding(vertical = 12.dp))
            Text("MUSIC • PRESENCE", color = Muted, fontSize = 10.sp, letterSpacing = 2.sp)
            Spacer(Modifier.height(18.dp))
            listOf("Home", "Profiles", "Automation", "Settings").forEach { item ->
                NavigationItem(item, page == item) { navigateToPage(item) }
            }
            Spacer(Modifier.weight(1f))
            Text(AppVersion, color = MaterialTheme.colorScheme.primary, fontSize = 10.sp)
            Text("Profiles sync through a one-time device code.", color = Muted, fontSize = 11.sp)
            TextButton(onClick = { openLegalDocument("https://rbxarty.github.io/R.MusEnce/privacy.html") }) { Text("Privacy Policy", color = MaterialTheme.colorScheme.primary) }
            TextButton(onClick = { openLegalDocument("https://rbxarty.github.io/R.MusEnce/terms.html") }) { Text("Terms of Use", color = MaterialTheme.colorScheme.primary) }
            TextButton(onClick = { openLegalDocument("https://rbxarty.github.io/R.MusEnce/license.html") }) { Text("License & Copyright", color = MaterialTheme.colorScheme.primary) }
        }
        Column(
            Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()).padding(34.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                if (pageHistory.isNotEmpty()) {
                    OutlinedButton(onClick = { navigateBack() }) { Text("← Back") }
                }
                Text(when(page) {
                    "Home" -> "Welcome back"
                    "Profiles" -> "Presence editor"
                    "Automation" -> "Automation"
                    else -> "Settings"
                }, fontSize = 30.sp, fontWeight = FontWeight.Bold)
            }
            Text(when(page) {
                "Home" -> "Your music activity, profiles and automation in one place."
                "Profiles" -> "Edit a local Rich Presence draft."
                "Automation" -> "Desktop automation will be added after the music-source integration."
                else -> "R.MusEnce desktop preferences."
            }, color = Muted, fontSize = 14.sp)
            when(page) {
                "Home" -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        InfoCard("DISCORD CONNECTION", connectionStatus, Modifier.weight(1f))
                        InfoCard("CURRENT ACTIVITY", currentActivity, Modifier.weight(1f))
                    }
                    GlassPanel("GET STARTED") {
                        Text("Connect to the Discord desktop app to enable automatic music Rich Presence.", color = Muted)
                        GradientButton("Open settings") { navigateToPage("Settings") }
                    }
                }
                "Profiles" -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            GlassPanel("ACTIVITY DETAILS") {
                                LabeledField("App name", activity) { activity = it; editorPrefs.put("sourceApp", it) }
                                LabeledField("Details", details) { details = it; editorPrefs.put("details", it) }
                                LabeledField("State", state) { state = it; editorPrefs.put("state", it) }
                                GradientButton("Publish to Discord") {
                                    runDiscordAction {
                                        val payload = PresenceMapper.fromTrack(
                                            PresenceTrack(
                                                title = details,
                                                artist = state,
                                                sourceAppName = activity,
                                                packageName = "desktop.manual",
                                                isPlaying = true
                                            ),
                                            System.currentTimeMillis() / 1_000L
                                        ) ?: error("Enter a track title before publishing.")
                                        client.publish(payload)
                                        "Rich Presence published."
                                    }
                                }
                                Text("Discord displays the registered application name. Activity type: Listening.", color = Muted, fontSize = 11.sp)
                            }
                        }
                        Column(Modifier.weight(1f)) {
                            GlassPanel("DISCORD PREVIEW") {
                                Text("R.MusEnce", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                                Text("Listening to $activity", fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
                                Text(details, color = Muted)
                                Text(state, color = Muted)
                                Spacer(Modifier.height(8.dp))
                                Text("00:00 elapsed", color = Muted, fontSize = 11.sp)
                            }
                        }
                    }
                }
                "Automation" -> GlassPanel("AUTOMATIC MUSIC PRESENCE") {
                    Text("Automatic detection starts when Discord is connected. Windows uses system media sessions; Linux uses MPRIS through playerctl.", color = Muted)
                    Text(currentActivity, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                    Text("Track changes are checked every 1.5 seconds. Paused activity clears after five minutes; stopped players clear after a short session-disconnect grace period.", color = Muted, fontSize = 12.sp)
                }
                else -> {
                    GlassPanel("APPEARANCE") {
                        Text("Theme", color = Muted, fontSize = 12.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("system" to "System", "light" to "Light", "dark" to "Dark", "cosmic" to "R.MusEnce").forEach { (key, label) ->
                                OutlinedButton(onClick = { onThemeChange(key) }) {
                                    Text(if (selectedTheme == key) "✓ $label" else label)
                                }
                            }
                        }
                        Text("Accent color", color = Muted, fontSize = 12.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                            AccentPalette.forEach { colorValue ->
                                Box(
                                    Modifier.size(28.dp).background(Color(colorValue), CircleShape)
                                        .border(if (selectedAccent == colorValue) 3.dp else 1.dp,
                                            if (selectedAccent == colorValue) MaterialTheme.colorScheme.onSurface else Color.White.copy(alpha = 0.35f), CircleShape)
                                        .clickable { onAccentChange(colorValue) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (selectedAccent == colorValue) Text("✓", color = Color.White, fontSize = 11.sp)
                                }
                            }
                        }
                        Text("Light and dark accents are saved independently on this computer. The R.MusEnce theme uses its built-in purple gradient.", color = Muted, fontSize = 11.sp)
                    }
                    GlassPanel("ACCOUNT & CLOUD") {
                        Text("Discord application is configured by R.MusEnce.", color = Muted, fontSize = 12.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            GradientButton(if (busy) "Please wait…" else "Connect Discord") { runDiscordAction { client.connect(DiscordApplicationId) } }
                            OutlinedButton(onClick = { client.close(); connectionStatus = "Disconnected" }, enabled = !busy) { Text("Disconnect") }
                        }
                        Text(connectionStatus, color = if (connectionStatus.startsWith("Connected") || connectionStatus.contains("published")) Color(0xFF8FE3B0) else Muted)
                        Text("Discord must be running on this computer. Uses local IPC; no Discord password, OAuth login or user token is requested.", color = Muted, fontSize = 11.sp)
                    }
                    GlassPanel("LEGAL DOCUMENTS") {
                        Text("Privacy, terms of use, source-code license and reserved brand rights.", color = Muted, fontSize = 12.sp)
                        GradientButton("Privacy Policy") { openLegalDocument("https://rbxarty.github.io/R.MusEnce/privacy.html") }
                        GradientButton("Terms of Use") { openLegalDocument("https://rbxarty.github.io/R.MusEnce/terms.html") }
                        GradientButton("License & Copyright") { openLegalDocument("https://rbxarty.github.io/R.MusEnce/license.html") }
                    }
                    GlassPanel("PRESENCE SETTINGS") {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("Automatic music Rich Presence", fontWeight = FontWeight.SemiBold)
                                Text("Publish detected music while Discord is connected.", color = Muted, fontSize = 11.sp)
                            }
                            Switch(
                                checked = discordPresenceEnabled,
                                onCheckedChange = {
                                    discordPresenceEnabled = it
                                    editorPrefs.putBoolean("discordPresenceEnabled", it)
                                }
                            )
                        }
                    }
                    GlassPanel("DEVICE SYNC") {
                        Text("Pair Android, Windows and Linux with a one-time code. Discord account data is not used.", color = Muted)
                        Text("Cloud profiles available: $syncedProfileCount", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                        Text(if (syncToken == null) "This device is not paired yet." else "This device is linked to a sync group. Revision: $syncRevision", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                        if (syncToken == null) {
                            GradientButton(if (syncBusy) "Please wait…" else "Create sync group") {
                                val initialPayload = buildDesktopSyncPayload(syncPayload)
                                runSyncAction {
                                    val token = syncClient.createDeviceToken()
                                    DesktopDeviceTokenStore.save(token)
                                    try {
                                        val registered = syncClient.registerDevice(token, syncPlatform)
                                        val written = syncClient.pushState(token, initialPayload, registered.revision)
                                        check(!written.conflict) { "Initial cloud sync conflicted. Try again." }
                                        withContext(Dispatchers.Main) {
                                            syncToken = token
                                            applyDesktopSyncSnapshot(written.snapshot)
                                            desktopProfileRevision++
                                            editorPrefs.putLong("profileRevision", desktopProfileRevision)
                                        }
                                    } catch (error: Exception) {
                                        DesktopDeviceTokenStore.clear()
                                        throw error
                                    }
                                    "Sync group created and desktop profile uploaded."
                                }
                            }
                            OutlinedTextField(
                                value = pairingInput,
                                onValueChange = { pairingInput = it.filter(Char::isLetterOrDigit).take(12).uppercase() },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true,
                                label = { Text("Enter a pairing code") },
                                placeholder = { Text("12-character code") }
                            )
                            GradientButton(if (syncBusy) "Please wait…" else "Pair this device") {
                                runSyncAction {
                                    require(pairingInput.length == 12) { "Enter the 12-character code." }
                                    val token = syncClient.createDeviceToken()
                                    DesktopDeviceTokenStore.save(token)
                                    var redeemed = false
                                    try {
                                        val snapshot = syncClient.redeemPairCode(pairingInput, token, syncPlatform)
                                        redeemed = true
                                        withContext(Dispatchers.Main) {
                                            syncToken = token
                                            applyDesktopSyncSnapshot(snapshot, loadActiveProfile = true)
                                            pairingInput = ""
                                        }
                                        val mergedPayload = withContext(Dispatchers.Main) {
                                            buildDesktopSyncPayload(syncPayload)
                                        }
                                        val merged = syncClient.pushState(token, mergedPayload, snapshot.revision)
                                        check(!merged.conflict) { "Cloud data changed during pairing. Sync again to merge." }
                                        withContext(Dispatchers.Main) {
                                            applyDesktopSyncSnapshot(merged.snapshot)
                                            desktopProfileRevision++
                                            editorPrefs.putLong("profileRevision", desktopProfileRevision)
                                        }
                                    } catch (error: Exception) {
                                        if (!redeemed) DesktopDeviceTokenStore.clear()
                                        throw error
                                    }
                                    "Device paired and cloud profiles imported."
                                }
                            }
                        } else {
                            GradientButton(if (syncBusy) "Please wait…" else "Sync profiles and settings now") {
                                val token = syncToken ?: return@GradientButton
                                val localPayload = buildDesktopSyncPayload(syncPayload)
                                val expectedRevision = syncRevision
                                runSyncAction {
                                    val first = syncClient.pushState(token, localPayload, expectedRevision)
                                    val finalSnapshot = if (first.conflict) {
                                        withContext(Dispatchers.Main) { applyDesktopSyncSnapshot(first.snapshot) }
                                        val mergedPayload = withContext(Dispatchers.Main) { buildDesktopSyncPayload(syncPayload) }
                                        val retry = syncClient.pushState(token, mergedPayload, first.snapshot.revision)
                                        check(!retry.conflict) { "Another device changed the cloud data. Try syncing again." }
                                        retry.snapshot
                                    } else first.snapshot
                                    withContext(Dispatchers.Main) {
                                        applyDesktopSyncSnapshot(finalSnapshot)
                                        desktopProfileRevision++
                                        editorPrefs.putLong("profileRevision", desktopProfileRevision)
                                    }
                                    "Desktop profile and cloud profiles synchronized."
                                }
                            }
                            GradientButton(if (syncBusy) "Please wait…" else "Generate pairing code") {
                                runSyncAction {
                                    val code = syncClient.createPairCode(syncToken!!, syncPlatform)
                                    withContext(Dispatchers.Main) { pairingCode = code.code }
                                    "Pairing code generated. It expires in five minutes."
                                }
                            }
                            if (pairingCode.isNotBlank()) {
                                Text("PAIRING CODE", color = Muted, fontSize = 11.sp)
                                Text(pairingCode.chunked(4).joinToString("-"), fontSize = 25.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                                Text("Valid for five minutes. Generate a new code if it expires.", color = Muted, fontSize = 11.sp)
                            }
                            OutlinedButton(onClick = {
                                runSyncAction {
                                    val token = syncToken ?: error("This device is not paired.")
                                    val revoked = syncClient.disconnectDevice(token)
                                    check(revoked) { "The server could not revoke this device." }
                                    withContext(Dispatchers.IO) { DesktopDeviceTokenStore.clear() }
                                    withContext(Dispatchers.Main) { syncToken = null; pairingCode = ""; syncRevision = 0L }
                                    "This device has been disconnected and its server token revoked."
                                }
                            }, enabled = !syncBusy) { Text("Disconnect this device") }
                        }
                        Text(syncStatus, color = if (syncStatus.contains("successfully") || syncStatus.contains("created")) Color(0xFF8FE3B0) else Muted, fontSize = 11.sp)
                        Text("The device token is kept in Windows user-level DPAPI protection or Linux Secret Service. On Linux, secret-tool (libsecret) is required.", color = Muted, fontSize = 11.sp)
                    }
                }
            }
        }
    }
    if (!legalConsentAccepted) {
        AlertDialog(
            onDismissRequest = { },
            title = { Text("Welcome to R.MusEnce", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Review and accept both legal documents before continuing. Opening a document does not count as acceptance.", color = Muted)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = acceptPrivacyPolicy, onCheckedChange = { acceptPrivacyPolicy = it })
                        Column {
                            Text("I have read and accept the", color = Color.White, fontSize = 12.sp)
                            TextButton(onClick = { openLegalDocument("https://rbxarty.github.io/R.MusEnce/privacy.html") }) { Text("Privacy Policy ↗") }
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = acceptTermsOfUse, onCheckedChange = { acceptTermsOfUse = it })
                        Column {
                            Text("I have read and accept the", color = Color.White, fontSize = 12.sp)
                            TextButton(onClick = { openLegalDocument("https://rbxarty.github.io/R.MusEnce/terms.html") }) { Text("Terms of Use ↗") }
                        }
                    }
                }
            },
            confirmButton = {
                Button(enabled = acceptPrivacyPolicy && acceptTermsOfUse, onClick = {
                    editorPrefs.put("legalConsentVersion", "1.1")
                    legalConsentAccepted = true
                }) { Text("Accept and continue") }
            },
            containerColor = Panel
        )
    }
}

@Composable
private fun NavigationItem(label: String, selected: Boolean, onClick: () -> Unit) {
    val cosmic = LocalDesktopAppearance.current == "cosmic"
    Surface(onClick = onClick, color = if (selected && !cosmic) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
        shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth().then(
            if (selected && cosmic) Modifier.background(cosmicGradient(), RoundedCornerShape(12.dp)) else Modifier
        )) {
        Text(label, Modifier.padding(horizontal = 14.dp, vertical = 13.dp),
            color = if (selected && cosmic) Color.White else if (selected) MaterialTheme.colorScheme.onPrimaryContainer else Muted, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
    }
}

@Composable
private fun InfoCard(label: String, value: String, modifier: Modifier = Modifier) {
    GlassPanel(label, modifier) { Text(value, fontSize = 19.sp, fontWeight = FontWeight.SemiBold) }
}

@Composable
private fun GlassPanel(title: String, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val cosmic = LocalDesktopAppearance.current == "cosmic"
    Column(modifier.fillMaxWidth()
        .background(if (cosmic) cosmicPanelGradient() else Brush.linearGradient(listOf(Panel, Panel)), RoundedCornerShape(18.dp))
        .border(1.dp, if (cosmic) cosmicGradient() else Brush.linearGradient(listOf(MaterialTheme.colorScheme.outline, MaterialTheme.colorScheme.outline)), RoundedCornerShape(18.dp))
        .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(title, color = MaterialTheme.colorScheme.primary, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.6.sp)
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
    val cosmic = LocalDesktopAppearance.current == "cosmic"
    Button(
        onClick = onClick,
        colors = ButtonDefaults.buttonColors(
            containerColor = if (cosmic) Color.Transparent else MaterialTheme.colorScheme.primary,
            contentColor = Color.White
        ),
        modifier = if (cosmic) Modifier.background(cosmicGradient(), RoundedCornerShape(50)) else Modifier
    ) { Text(label) }
}
