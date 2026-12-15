package ru.rbarty.ymusence.ui

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import ru.rbarty.ymusence.InstallCounter
import ru.rbarty.ymusence.sync.AndroidDeviceTokenStore
import ru.rbarty.ymusence.shared.DeviceSyncClient
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ru.rbarty.ymusence.BuildConfig
import ru.rbarty.ymusence.R
import ru.rbarty.ymusence.media.MusicSessionState
import ru.rbarty.ymusence.presence.DiscordPresenceMapper
import ru.rbarty.ymusence.presence.DiscordPresenceRuntime
import ru.rbarty.ymusence.presence.PresenceDiagnostics
import java.util.UUID
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch

private val Night = Color(0xFF07040F)
private val Deep = Color(0xFF10091F)
private val Violet = Color(0xFF842BFF)
private val Purple = Color(0xFF6415D9)
private val Magenta = Color(0xFFE000B8)
private val Red = Color(0xFFFF244D)
private val Muted = Color(0xFFB9A6D0)
private val Glass = Color(0xCC171024)

private fun diagonal(colors: List<Color>) = Brush.linearGradient(
    colors = colors,
    start = Offset.Zero,
    end = Offset(900f, 900f)
)

@Composable
private fun fieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = Color.White,
    unfocusedTextColor = Color.White,
    focusedBorderColor = Magenta,
    unfocusedBorderColor = Color(0xFF8A5AA8).copy(alpha = 0.48f),
    focusedLabelColor = Color(0xFFE8B7FF),
    unfocusedLabelColor = Muted,
    cursorColor = Magenta
)

@Composable
fun YMusenceApp(listenerAccess: Boolean, onOpenNotificationSettings: () -> Unit) {
    var page by remember { mutableStateOf("home") }
    var installCount by remember { mutableStateOf<Long?>(null) }
    var uniqueDeviceCount by remember { mutableStateOf<Long?>(null) }
    var installCountLoading by remember { mutableStateOf(true) }
    var uniqueDeviceCountLoading by remember { mutableStateOf(true) }
    var statsRefreshing by remember { mutableStateOf(true) }
    var statsRefreshKey by remember { mutableIntStateOf(0) }
    var menuExpanded by remember { mutableStateOf(false) }
    val track by MusicSessionState.track.collectAsState()
    val context = LocalContext.current
    val appBrandName = BuildConfig.APP_DISPLAY_NAME
    val activity = context as? Activity
    val prefs = remember(context) { context.getSharedPreferences("presence_draft", Context.MODE_PRIVATE) }
    val powerManager = remember(context) { context.getSystemService(Context.POWER_SERVICE) as PowerManager }
    var batteryOptimizationIgnored by remember {
        mutableStateOf(powerManager.isIgnoringBatteryOptimizations(context.packageName))
    }
    var showBackgroundDialog by remember {
        mutableStateOf(!prefs.getBoolean("background_permission_prompt_shown", false))
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                batteryOptimizationIgnored = powerManager.isIgnoringBatteryOptimizations(context.packageName)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val syncDeviceId = remember(prefs) {
        prefs.getString("syncDeviceId", null) ?: UUID.randomUUID().toString().also {
            prefs.edit().putString("syncDeviceId", it).apply()
        }
    }
    val installRegistrationId = remember(prefs) {
        prefs.getString("installRegistrationId", null) ?: syncDeviceId.also {
            prefs.edit().putString("installRegistrationId", it).apply()
        }
    }
    val deviceIdHash = remember(context) {
        val androidId = Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID)
        androidId?.takeIf { it.isNotBlank() }?.let {
            val bytes = MessageDigest.getInstance("SHA-256")
                .digest(("ymusence:unique-device:v1:" + it).toByteArray(Charsets.UTF_8))
            bytes.joinToString("") { byte -> "%02x".format(byte) }
        }
    }

    var appName by remember { mutableStateOf(prefs.getString("appName", appBrandName) ?: appBrandName) }
    var details by remember { mutableStateOf(prefs.getString("details", "Listening to music") ?: "") }
    var state by remember { mutableStateOf(prefs.getString("state", "On repeat") ?: "") }
    var largeImage by remember { mutableStateOf(prefs.getString("largeImage", "ymusence") ?: "") }
    var smallImage by remember { mutableStateOf(prefs.getString("smallImage", "") ?: "") }
    var saved by remember { mutableStateOf(false) }
    var profileName by remember { mutableStateOf("My presence") }
    var activeProfile by remember { mutableStateOf(prefs.getString("activeProfile", "") ?: "") }
    var renameTarget by remember { mutableStateOf<String?>(null) }
    var deleteTarget by remember { mutableStateOf<String?>(null) }
    var renameValue by remember { mutableStateOf("") }
    var profileNames by remember { mutableStateOf<List<String>>(prefs.getStringSet("profiles", emptySet<String>())?.toList()?.sorted() ?: emptyList()) }
    var profilesExpanded by remember { mutableStateOf(false) }
    var autoTrackDraft by remember { mutableStateOf(prefs.getBoolean("autoTrackDraft", false)) }
    var discordPresenceEnabled by remember { mutableStateOf(prefs.getBoolean("discordPresenceEnabled", false)) }
    val syncClient = remember { DeviceSyncClient() }
    val syncScope = rememberCoroutineScope()
    var syncToken by remember { mutableStateOf(AndroidDeviceTokenStore.load(context)) }
    var syncStatus by remember { mutableStateOf("Cloud sync is not connected.") }
    var syncBusy by remember { mutableStateOf(false) }
    var pairingCode by remember { mutableStateOf("") }
    var pairingInput by remember { mutableStateOf("") }
    var syncRevision by remember { mutableLongStateOf(prefs.getLong("syncRevision", 0L)) }
    var discordPresenceStatus by remember { mutableStateOf(context.getString(R.string.discord_presence_disabled)) }
    var transferMessage by remember { mutableStateOf("") }
    var pendingBackupJson by remember { mutableStateOf("") }
    var pendingDiagnosticsText by remember { mutableStateOf("") }
    var diagnosticsExportMessage by remember { mutableStateOf("") }
    val createDiagnosticsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        diagnosticsExportMessage = if (uri == null) {
            "Export cancelled."
        } else {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use {
                    it.write(pendingDiagnosticsText)
                } ?: throw IllegalStateException("Unable to open destination")
                "Diagnostics file exported. Attach it to your message here."
            }.getOrElse { "Could not export diagnostics: ${it.javaClass.simpleName}" }
        }
    }
    fun runSyncAction(action: suspend () -> String) {
        if (syncBusy) return
        syncScope.launch {
            syncBusy = true
            try {
                syncStatus = action()
            } catch (error: Exception) {
                syncStatus = error.message ?: "Cloud sync request failed."
            } finally {
                syncBusy = false
            }
        }
    }

    fun buildSyncPayload(): String {
        val profiles = org.json.JSONArray()
        profileNames.forEach { name ->
            prefs.getString("profile:" + name, null)?.let { raw ->
                runCatching {
                    profiles.put(org.json.JSONObject().put("name", name).put("data", org.json.JSONObject(raw)))
                }
            }
        }
        val settings = org.json.JSONObject()
            .put("autoTrackDraft", autoTrackDraft)
            .put("discordPresenceEnabled", discordPresenceEnabled)
        return org.json.JSONObject()
            .put("profiles", profiles)
            .put("settings", settings)
            .put("activeProfile", activeProfile)
            .toString()
    }

    fun applySyncPayload(payloadJson: String) {
        val root = org.json.JSONObject(payloadJson)
        val remoteProfiles = root.optJSONArray("profiles") ?: org.json.JSONArray()
        val names = profileNames.toMutableSet()
        val importedNames = linkedMapOf<String, String>()
        val editor = prefs.edit()
        for (index in 0 until remoteProfiles.length()) {
            val item = remoteProfiles.optJSONObject(index) ?: continue
            val originalName = item.optString("name").trim()
            val remoteData = item.optJSONObject("data") ?: continue
            if (originalName.isBlank()) continue
            val localRaw = prefs.getString("profile:" + originalName, null)
            val remoteId = remoteData.optString("profileId")
            val localData = localRaw?.let { runCatching { org.json.JSONObject(it) }.getOrNull() }
            val localId = localData?.optString("profileId").orEmpty()
            if (localRaw == null) {
                names.add(originalName)
                editor.putString("profile:" + originalName, remoteData.toString())
                importedNames[originalName] = originalName
            } else if (remoteId.isNotBlank() && remoteId == localId) {
                if (remoteData.optLong("revision", 0L) > (localData?.optLong("revision", 0L) ?: 0L)) {
                    editor.putString("profile:" + originalName, remoteData.toString())
                }
                importedNames[originalName] = originalName
            } else {
                var target = originalName + " (synced)"
                var suffix = 2
                while (target in names) {
                    target = originalName + " (synced " + suffix + ")"
                    suffix++
                }
                names.add(target)
                editor.putString("profile:" + target, remoteData.toString())
                importedNames[originalName] = target
            }
        }
        val settings = root.optJSONObject("settings") ?: org.json.JSONObject()
        autoTrackDraft = settings.optBoolean("autoTrackDraft", autoTrackDraft)
        discordPresenceEnabled = settings.optBoolean("discordPresenceEnabled", discordPresenceEnabled)
        val requestedActive = root.optString("activeProfile")
        val nextActive = importedNames[requestedActive] ?: activeProfile
        editor.putStringSet("profiles", names.toSet())
            .putString("activeProfile", nextActive)
            .putBoolean("autoTrackDraft", autoTrackDraft)
            .putBoolean("discordPresenceEnabled", discordPresenceEnabled)
            .apply()
        profileNames = names.toList().sorted()
        activeProfile = nextActive
        DiscordPresenceRuntime.setEnabled(discordPresenceEnabled, prefs)
    }

    LaunchedEffect(Unit) {
        val token = syncToken ?: return@LaunchedEffect
        runCatching {
            val snapshot = withContext(Dispatchers.IO) { syncClient.fetchState(token) }
            applySyncPayload(snapshot.payload.toString())
            syncRevision = snapshot.revision
            prefs.edit().putLong("syncRevision", syncRevision).apply()
            syncStatus = "Cloud profiles and settings loaded."
        }.onFailure {
            syncStatus = it.message ?: "Could not load cloud data."
        }
    }

    val backupExportedText = stringResource(R.string.backup_exported)
    val backupExportFailedText = stringResource(R.string.backup_export_failed)
    val backupImportedText = stringResource(R.string.backup_imported)
    val backupImportFailedText = stringResource(R.string.backup_import_failed)
    val backupInvalidText = stringResource(R.string.backup_invalid)
    val createBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri == null) {
            transferMessage = ""
        } else {
            transferMessage = try {
                context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use {
                    it.write(pendingBackupJson)
                } ?: throw IllegalStateException("Unable to open destination")
                backupExportedText
            } catch (_: Exception) {
                backupExportFailedText
            }
        }
    }
    val openBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            transferMessage = try {
                val raw = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                    ?: throw IllegalStateException("Unable to read backup")
                val root = org.json.JSONObject(raw)
                if (root.optString("format") != "ymusence-profile-backup" || root.optInt("version") != 1) {
                    throw IllegalArgumentException("Unsupported backup")
                }
                val entries = root.optJSONArray("profiles") ?: throw IllegalArgumentException("Missing profiles")
                if (entries.length() == 0) throw IllegalArgumentException("Empty backup")
                val existingNames = profileNames.toMutableSet()
                val existingIds = profileNames.mapNotNull { name ->
                    prefs.getString("profile:" + name, null)?.let { org.json.JSONObject(it).optString("profileId").takeIf { id -> id.isNotBlank() } }
                }.toMutableSet()
                val importedNames = linkedMapOf<String, String>()
                val editor = prefs.edit()
                var importedCount = 0
                for (index in 0 until entries.length()) {
                    val entry = entries.optJSONObject(index) ?: throw IllegalArgumentException("Invalid profile entry")
                    val originalName = entry.optString("name").trim()
                    if (originalName.isBlank()) throw IllegalArgumentException("Empty profile name")
                    val data = entry.optJSONObject("data") ?: throw IllegalArgumentException("Invalid profile data")
                    var finalName = originalName
                    var suffix = 2
                    while (finalName in existingNames) {
                        finalName = originalName + " (imported " + suffix + ")"
                        suffix++
                    }
                    existingNames.add(finalName)
                    var profileId = data.optString("profileId").ifBlank { UUID.randomUUID().toString() }
                    if (profileId in existingIds) profileId = UUID.randomUUID().toString()
                    existingIds.add(profileId)
                    data.put("profileId", profileId)
                        .put("schemaVersion", 1)
                        .put("revision", 1L)
                        .put("updatedAtEpochMs", System.currentTimeMillis())
                        .put("modifiedByDeviceId", syncDeviceId)
                    editor.putString("profile:" + finalName, data.toString())
                    importedNames[originalName] = finalName
                    importedCount++
                }
                val mergedNames = existingNames.toList().sorted()
                val requestedActive = root.optString("activeProfile")
                val restoredActive = importedNames[requestedActive] ?: activeProfile
                editor.putStringSet("profiles", mergedNames.toSet())
                    .putString("activeProfile", restoredActive)
                    .apply()
                profileNames = mergedNames
                activeProfile = restoredActive
                "$backupImportedText ($importedCount)"
            } catch (_: Exception) {
                backupImportFailedText + " " + backupInvalidText
            }
        }
    }

    LaunchedEffect(installRegistrationId, deviceIdHash, statsRefreshKey) {
        statsRefreshing = true
        installCountLoading = true
        uniqueDeviceCountLoading = true
        val results = withContext(Dispatchers.IO) {
            val installs = runCatching { InstallCounter.registerAndGet(installRegistrationId) }.getOrNull()
            val devices = deviceIdHash?.let { hash ->
                runCatching { InstallCounter.registerDeviceAndGet(hash) }.getOrNull()
            }
            installs to devices
        }
        installCount = results.first
        uniqueDeviceCount = results.second
        installCountLoading = false
        uniqueDeviceCountLoading = false
        statsRefreshing = false
    }

    LaunchedEffect(track?.title, track?.artist, track?.isPlaying, autoTrackDraft) {
        if (autoTrackDraft && track?.isPlaying == true) {
            details = track?.title?.takeIf { it.isNotBlank() } ?: details
            state = track?.artist?.takeIf { it.isNotBlank() } ?: state
        }
    }

    LaunchedEffect(
        activity,
        discordPresenceEnabled,
        track?.title,
        track?.artist,
        track?.isPlaying,
        track?.durationMs
    ) {
        if (activity == null || !DiscordPresenceRuntime.initialize(activity, prefs)) {
            if (discordPresenceEnabled) {
                discordPresenceStatus = DiscordPresenceRuntime.lastError()
                    ?: context.getString(R.string.discord_presence_unavailable)
            } else {
                discordPresenceStatus = context.getString(R.string.discord_presence_disabled)
            }
            return@LaunchedEffect
        }
        DiscordPresenceRuntime.setEnabled(discordPresenceEnabled, prefs)
        val currentTrack = track
        if (currentTrack == null) {
            DiscordPresenceRuntime.onTrackChanged(null)
            discordPresenceStatus = context.getString(
                if (discordPresenceEnabled) R.string.discord_presence_no_track
                else R.string.discord_presence_disabled
            )
            return@LaunchedEffect
        }
        DiscordPresenceRuntime.onTrackChanged(currentTrack)
        discordPresenceStatus = context.getString(
            when {
                !discordPresenceEnabled -> R.string.discord_presence_disabled
                currentTrack.isPlaying -> R.string.discord_presence_publishing
                else -> R.string.discord_presence_paused
            }
        )
    }

    if (showBackgroundDialog) {
        AlertDialog(
            onDismissRequest = {
                showBackgroundDialog = false
                prefs.edit().putBoolean("background_permission_prompt_shown", true).apply()
            },
            title = { Text(stringResource(R.string.background_activity_title), color = Color.White) },
            text = { Text(stringResource(R.string.background_activity_description), color = Muted) },
            confirmButton = {
                TextButton(onClick = {
                    showBackgroundDialog = false
                    prefs.edit().putBoolean("background_permission_prompt_shown", true).apply()
                    val intent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                    runCatching { context.startActivity(intent) }.onFailure {
                        context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.parse("package:" + context.packageName)))
                    }
                }) { Text(stringResource(R.string.background_activity_open), color = Magenta) }
            },
            dismissButton = {
                TextButton(onClick = {
                    showBackgroundDialog = false
                    prefs.edit().putBoolean("background_permission_prompt_shown", true).apply()
                }) { Text(stringResource(R.string.later), color = Muted) }
            },
            containerColor = Deep
        )
    }

    Surface(Modifier.fillMaxSize(), color = Night) {
        Box(Modifier.fillMaxSize().background(
            Brush.linearGradient(
                colors = listOf(Color(0xFF10091F), Night, Color(0xFF19091D), Color(0xFF080510)),
                start = Offset.Zero, end = Offset(1100f, 1800f)
            )
        )) {
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 9.dp)) {
                // Persistent Quello-inspired glass header.
                Row(
                    Modifier.fillMaxWidth()
                        .background(diagonal(listOf(Color(0xFF35105F), Color(0xFF21102F), Color(0xFF5A103E))), RoundedCornerShape(24.dp))
                        .border(1.dp, diagonal(listOf(Violet, Magenta, Red)), RoundedCornerShape(24.dp))
                        .padding(horizontal = 11.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box {
                        Box(Modifier.size(39.dp).clip(CircleShape)
                            .background(Color(0xFF32144F)).clickable { menuExpanded = true },
                            contentAlignment = Alignment.Center) {
                            Text("☰", color = Color.White, fontSize = 21.sp)
                        }
                        DropdownMenu(
                            expanded = menuExpanded,
                            onDismissRequest = { menuExpanded = false },
                            modifier = Modifier
                                .width(232.dp)
                                .background(
                                    Brush.linearGradient(
                                        colors = listOf(Color(0xF51D102D), Color(0xF5120B20), Color(0xF5260D2A)),
                                        start = Offset.Zero,
                                        end = Offset(420f, 900f)
                                    ),
                                    RoundedCornerShape(22.dp)
                                )
                                .border(
                                    1.dp,
                                    Brush.linearGradient(listOf(Violet, Magenta, Red)),
                                    RoundedCornerShape(22.dp)
                                ),
                            shape = RoundedCornerShape(22.dp),
                            containerColor = Color.Transparent,
                            tonalElevation = 0.dp,
                            shadowElevation = 18.dp
                        ) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.home_tab), color = Color.White, fontWeight = FontWeight.SemiBold) },
                                onClick = { page = "home"; menuExpanded = false },
                                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp)
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.editor_tab), color = Color.White) },
                                onClick = { page = "editor"; menuExpanded = false },
                                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp)
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.profiles_tab), color = Color.White) },
                                onClick = { page = "profiles"; menuExpanded = false },
                                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp)
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.statistics_tab), color = Color.White) },
                                onClick = { page = "stats"; menuExpanded = false },
                                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp)
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.automation), color = Color.White) },
                                onClick = { page = "automation"; menuExpanded = false },
                                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp)
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.about_tab), color = Color.White) },
                                onClick = { page = "about"; menuExpanded = false },
                                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp)
                            )
                        }
                    }
                    Spacer(Modifier.width(10.dp))
                    Box(
                        Modifier.size(43.dp).clip(RoundedCornerShape(13.dp))
                            .background(diagonal(listOf(Violet, Magenta, Red)))
                            .border(1.dp, Color.White.copy(alpha = .25f), RoundedCornerShape(13.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            painter = painterResource(R.drawable.ymusence_icon),
                            contentDescription = appBrandName,
                            modifier = Modifier.fillMaxSize().padding(3.dp).clip(RoundedCornerShape(10.dp)),
                            contentScale = ContentScale.Fit
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(appBrandName, color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                        Text("Your presence. Your atmosphere.", color = Muted, fontSize = 9.sp)
                    }
                    Box(Modifier.background(diagonal(listOf(Violet.copy(alpha = .35f), Magenta.copy(alpha = .25f), Red.copy(alpha = .25f))), CircleShape)
                        .border(1.dp, Magenta.copy(alpha = .55f), CircleShape).padding(horizontal = 11.dp, vertical = 8.dp)) {
                        Text("BETA", color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                    }
                }

                Spacer(Modifier.height(15.dp))
                PullToRefreshBox(
                    isRefreshing = statsRefreshing,
                    onRefresh = { if (!statsRefreshing) statsRefreshKey++ },
                    modifier = Modifier.weight(1f).fillMaxWidth()
                ) {
                    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(15.dp)) {
                    when (page) {
                        "home" -> {
                            PageHeading(stringResource(R.string.home_tab), "Your presence. Your atmosphere.")
                            Row(Modifier.fillMaxWidth().background(Glass, RoundedCornerShape(19.dp))
                                .border(1.dp, Color.White.copy(alpha = .10f), RoundedCornerShape(19.dp)).padding(4.dp)) {
                                PageButton(stringResource(R.string.home_tab), true, Modifier.weight(1f)) { page = "home" }
                                PageButton(stringResource(R.string.editor_tab), false, Modifier.weight(1f)) { page = "editor" }
                            }
                            Panel(stringResource(R.string.music_access_title).uppercase(), accent = true) {
                                Text(stringResource(if (listenerAccess) R.string.music_access_enabled else R.string.music_access_disabled),
                                    color = if (listenerAccess) Color(0xFF9AF0D1) else Color(0xFFFFC58C), fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                                Spacer(Modifier.height(6.dp))
                                Text(stringResource(R.string.music_access_description), color = Muted, fontSize = 12.sp, lineHeight = 18.sp)
                                Spacer(Modifier.height(14.dp))
                                GradientButton(stringResource(R.string.grant_access), onOpenNotificationSettings)
                            }
                            Panel(stringResource(R.string.background_activity_title).uppercase(), accent = true) {
                                Text(
                                    stringResource(if (batteryOptimizationIgnored) R.string.background_activity_enabled else R.string.background_activity_limited),
                                    color = if (batteryOptimizationIgnored) Color(0xFF9AF0D1) else Color(0xFFFFC58C),
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(stringResource(R.string.background_activity_description), color = Muted, fontSize = 12.sp, lineHeight = 18.sp)
                                Spacer(Modifier.height(12.dp))
                                GradientButton(stringResource(R.string.background_activity_open), onClick = {
                                    val intent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                                    runCatching { context.startActivity(intent) }.onFailure {
                                        context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                            Uri.parse("package:" + context.packageName)))
                                    }
                                })
                            }
                            Panel(stringResource(R.string.now_playing).uppercase()) {
                                if (!listenerAccess || track == null) {
                                    Text(stringResource(R.string.nothing_playing), color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                                } else {
                                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                        track?.artwork?.let { cover ->
                                            Image(
                                                bitmap = cover.asImageBitmap(),
                                                contentDescription = stringResource(R.string.album_artwork),
                                                modifier = Modifier.size(76.dp).clip(RoundedCornerShape(13.dp)),
                                                contentScale = ContentScale.Crop
                                            )
                                        }
                                        Column(Modifier.weight(1f)) {
                                            Text(track?.title?.ifBlank { "Unknown track" } ?: "", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                                            Text(track?.artist?.ifBlank { "Unknown artist" } ?: "", color = Muted, fontSize = 13.sp)
                                            if (!track?.album.isNullOrBlank()) Text(track?.album.orEmpty(), color = Muted, fontSize = 11.sp)
                                            Text(stringResource(if (track?.isPlaying == true) R.string.playing else R.string.paused), color = Color(0xFFE88BFF), fontSize = 11.sp)
                                        }
                                    }
                                    val durationMs = track?.durationMs ?: 0L
                                    val positionMs = track?.positionMs ?: 0L
                                    if (durationMs > 0L) {
                                        Spacer(Modifier.height(5.dp))
                                        LinearProgressIndicator(
                                            progress = { (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) },
                                            modifier = Modifier.fillMaxWidth(),
                                            color = Magenta,
                                            trackColor = Color.White.copy(alpha = .14f)
                                        )
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                            Text(formatTrackTime(positionMs), color = Muted, fontSize = 10.sp)
                                            Text(formatTrackTime(durationMs), color = Muted, fontSize = 10.sp)
                                        }
                                    }
                                }
                            }
                            Text(stringResource(R.string.workspace).uppercase(), color = Muted, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
                            FeatureCard(stringResource(R.string.music_presence), stringResource(R.string.music_presence_desc), "♫", "MEDIA") {
                                discordPresenceEnabled = true
                                DiscordPresenceRuntime.setEnabled(true, prefs)
                                page = "automation"
                            }
                            FeatureCard(stringResource(R.string.custom_presence), stringResource(R.string.custom_presence_desc), "✦", "EDITOR") { page = "editor" }
                            FeatureCard(stringResource(R.string.automation), stringResource(R.string.automation_desc), "⌁", "RULES") { page = "automation" }
                        }
                        "editor" -> {
                            PageHeading(stringResource(R.string.editor_title), stringResource(R.string.editor_description))
                            Panel(stringResource(R.string.presence_preview).uppercase()) {
                                Text(appName.ifBlank { "Application name" }, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                                Text(stringResource(R.string.playing_status), color = Color(0xFFE18AFF), fontSize = 10.sp)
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
                                GradientButton(stringResource(R.string.load_profile)) { profilesExpanded = true }
                                DropdownMenu(expanded = profilesExpanded, onDismissRequest = { profilesExpanded = false }) {
                                    if (profileNames.isEmpty()) DropdownMenuItem(text = { Text(stringResource(R.string.no_profiles)) }, onClick = { profilesExpanded = false })
                                    else profileNames.forEach { name ->
                                        DropdownMenuItem(text = { Text(name) }, onClick = {
                                            val json = prefs.getString("profile:" + name, null)
                                            if (json != null) {
                                                val data = ensureProfileMetadata(prefs, name, json, syncDeviceId)
                                                profileName = name
                                                activeProfile = name
                                                prefs.edit().putString("activeProfile", name).apply()
                                                appName = data.optString("appName", appBrandName)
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
                            EditorField(stringResource(R.string.app_name_field), appName, { appName = it; saved = false })
                            EditorField(stringResource(R.string.details_field), details, { details = it; saved = false })
                            EditorField(stringResource(R.string.state_field), state, { state = it; saved = false })
                            EditorField(stringResource(R.string.large_image_field), largeImage, { largeImage = it; saved = false })
                            EditorField(stringResource(R.string.small_image_field), smallImage, { smallImage = it; saved = false })
                            GradientButton(stringResource(if (saved) R.string.draft_saved else R.string.save_draft)) {
                                prefs.edit().putString("appName", appName).putString("details", details).putString("state", state)
                                    .putString("largeImage", largeImage).putString("smallImage", smallImage).apply()
                                saved = true
                            }
                            GradientButton(stringResource(R.string.save_profile)) {
                                val safeName = profileName.trim().ifBlank { "My presence" }
                                val previous = prefs.getString("profile:" + safeName, null)?.let { org.json.JSONObject(it) }
                                val data = org.json.JSONObject().put("appName", appName).put("details", details)
                                    .put("state", state).put("largeImage", largeImage).put("smallImage", smallImage)
                                    .put("profileId", previous?.optString("profileId")?.takeIf { it.isNotBlank() } ?: UUID.randomUUID().toString())
                                    .put("schemaVersion", 1)
                                    .put("revision", (previous?.optLong("revision", 0L) ?: 0L) + 1L)
                                    .put("updatedAtEpochMs", System.currentTimeMillis())
                                    .put("modifiedByDeviceId", syncDeviceId)
                                val updated = (profileNames + safeName).distinct().sorted()
                                prefs.edit().putString("profile:" + safeName, data.toString()).putStringSet("profiles", updated.toSet())
                                    .putString("activeProfile", safeName).apply()
                                profileName = safeName
                                activeProfile = safeName
                                profileNames = updated
                                saved = true
                            }
                            Text(stringResource(R.string.editor_local_note), color = Muted, fontSize = 10.sp)
                        }
                        "profiles" -> {
                            PageHeading(stringResource(R.string.profiles_tab), stringResource(R.string.profiles_description))
                            Panel(stringResource(R.string.profile_backup_title).uppercase(), accent = true) {
                                Text(stringResource(R.string.profile_backup_description), color = Muted, fontSize = 11.sp, lineHeight = 16.sp)
                                Spacer(Modifier.height(10.dp))
                                GradientButton(stringResource(R.string.export_profiles)) {
                                    try {
                                        val exported = org.json.JSONArray()
                                        profileNames.forEach { name ->
                                            val raw = prefs.getString("profile:" + name, null)
                                            if (raw != null) {
                                                val data = ensureProfileMetadata(prefs, name, raw, syncDeviceId)
                                                exported.put(org.json.JSONObject().put("name", name).put("data", data))
                                            }
                                        }
                                        pendingBackupJson = org.json.JSONObject()
                                            .put("format", "ymusence-profile-backup")
                                            .put("version", 1)
                                            .put("exportedAtEpochMs", System.currentTimeMillis())
                                            .put("activeProfile", activeProfile)
                                            .put("profiles", exported)
                                            .toString(2)
                                        createBackupLauncher.launch("$appBrandName-backup.json")
                                    } catch (_: Exception) {
                                        transferMessage = backupExportFailedText
                                    }
                                }
                                GradientButton(stringResource(R.string.import_profiles)) {
                                    openBackupLauncher.launch(arrayOf("application/json", "text/*"))
                                }
                                if (transferMessage.isNotBlank()) {
                                    Text(transferMessage, color = Color(0xFF9AF0D1), fontSize = 11.sp)
                                }
                            }
                            if (profileNames.isEmpty()) Panel(stringResource(R.string.profiles_tab).uppercase()) {
                                Text(stringResource(R.string.no_profiles), color = Muted, fontSize = 13.sp)
                                GradientButton(stringResource(R.string.editor_tab)) { page = "editor" }
                            } else profileNames.forEach { name ->
                                val isActive = name == activeProfile
                                Panel(name, accent = isActive) {
                                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                        Text(stringResource(R.string.saved_profile_local), color = Muted, fontSize = 11.sp, modifier = Modifier.weight(1f))
                                        if (isActive) Text(stringResource(R.string.active_profile), color = Color(0xFF9AF0D1), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                    }
                                    Spacer(Modifier.height(10.dp))
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                                        TextButton(onClick = {
                                            val json = prefs.getString("profile:" + name, null)
                                            if (json != null) {
                                                val data = ensureProfileMetadata(prefs, name, json, syncDeviceId)
                                                profileName = name
                                                activeProfile = name
                                                prefs.edit().putString("activeProfile", name).apply()
                                                appName = data.optString("appName", appBrandName)
                                                details = data.optString("details", "")
                                                state = data.optString("state", "")
                                                largeImage = data.optString("largeImage", "")
                                                smallImage = data.optString("smallImage", "")
                                                saved = true
                                                page = "editor"
                                            }
                                        }) { Text(stringResource(R.string.open_profile), color = Color.White) }
                                        TextButton(onClick = {
                                            val source = prefs.getString("profile:" + name, null)
                                            if (source != null) {
                                                val original = ensureProfileMetadata(prefs, name, source, syncDeviceId)
                                                var copyName = name + " (copy)"
                                                var index = 2
                                                while (copyName in profileNames) {
                                                    copyName = name + " (copy " + index + ")"
                                                    index++
                                                }
                                                val updated = (profileNames + copyName).sorted()
                                                val duplicate = org.json.JSONObject(original.toString())
                                                duplicate.put("profileId", UUID.randomUUID().toString())
                                                    .put("revision", 1L)
                                                    .put("updatedAtEpochMs", System.currentTimeMillis())
                                                    .put("modifiedByDeviceId", syncDeviceId)
                                                prefs.edit().putString("profile:" + copyName, duplicate.toString())
                                                    .putStringSet("profiles", updated.toSet()).apply()
                                                profileNames = updated
                                            }
                                        }) { Text(stringResource(R.string.duplicate_profile), color = Color(0xFFE8B7FF)) }
                                    }
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                                        TextButton(onClick = { renameTarget = name; renameValue = name }) {
                                            Text(stringResource(R.string.rename_profile), color = Color(0xFFE8B7FF))
                                        }
                                        TextButton(onClick = { deleteTarget = name }) {
                                            Text(stringResource(R.string.delete_profile), color = Color(0xFFFF8A9A))
                                        }
                                    }
                                }
                            }
                            GradientButton(stringResource(R.string.editor_tab)) { page = "editor" }
                        }
                        "automation" -> {
                            PageHeading(stringResource(R.string.automation), stringResource(R.string.automation_screen_description))
                            Panel(stringResource(R.string.track_automation_title).uppercase(), accent = true) {
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(stringResource(R.string.auto_track_draft), color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                                        Spacer(Modifier.height(4.dp))
                                        Text(stringResource(R.string.auto_track_draft_description), color = Muted, fontSize = 11.sp, lineHeight = 16.sp)
                                    }
                                    Switch(
                                        checked = autoTrackDraft,
                                        onCheckedChange = {
                                            autoTrackDraft = it
                                            prefs.edit().putBoolean("autoTrackDraft", it).apply()
                                        }
                                    )
                                }
                            }
                            Panel(stringResource(R.string.discord_presence_title).uppercase(), accent = true) {
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(stringResource(R.string.discord_presence_enable), color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                                        Spacer(Modifier.height(4.dp))
                                        Text(stringResource(R.string.discord_presence_enable_description), color = Muted, fontSize = 11.sp, lineHeight = 16.sp)
                                    }
                                    Switch(
                                        checked = discordPresenceEnabled,
                                        onCheckedChange = { enabled ->
                                            discordPresenceEnabled = enabled
                                            DiscordPresenceRuntime.setEnabled(enabled, prefs)
                                        }
                                    )
                                }
                                Text(discordPresenceStatus, color = if (discordPresenceEnabled) Color(0xFF9AF0D1) else Muted, fontSize = 11.sp, lineHeight = 16.sp)
                            }
                            Panel("DEVICE SYNC", accent = true) {
                                Text(
                                    "Connect Android, Windows and Linux with a one-time code. Discord account data is not used.",
                                    color = Muted, fontSize = 11.sp, lineHeight = 16.sp
                                )
                                Text(
                                    if (syncToken == null) "This device is not paired yet."
                                    else "This device is linked to a sync group. Revision: $syncRevision",
                                    color = Color(0xFFE18AFF), fontSize = 13.sp, fontWeight = FontWeight.SemiBold
                                )
                                if (syncToken == null) {
                                    GradientButton(if (syncBusy) "Please wait…" else "Create sync group") {
                                        runSyncAction {
                                            val token = syncClient.createDeviceToken()
                                            val initialPayload = buildSyncPayload()
                                            val snapshot = withContext(Dispatchers.IO) {
                                                AndroidDeviceTokenStore.save(context, token)
                                                try {
                                                    val registered = syncClient.registerDevice(token, "android")
                                                    val written = syncClient.pushState(token, initialPayload, registered.revision)
                                                    check(!written.conflict) { "Initial cloud sync conflicted. Try again." }
                                                    written.snapshot
                                                } catch (error: Exception) {
                                                    AndroidDeviceTokenStore.clear(context)
                                                    throw error
                                                }
                                            }
                                            syncToken = token
                                            syncRevision = snapshot.revision
                                            prefs.edit().putLong("syncRevision", syncRevision).apply()
                                            "Sync group created and local profiles/settings uploaded."
                                        }
                                    }
                                    OutlinedTextField(
                                        value = pairingInput,
                                        onValueChange = { pairingInput = it.filter(Char::isLetterOrDigit).take(12).uppercase() },
                                        modifier = Modifier.fillMaxWidth(),
                                        singleLine = true,
                                        label = { Text("Pairing code", color = Muted) },
                                        placeholder = { Text("12-character code") },
                                        colors = fieldColors()
                                    )
                                    GradientButton(if (syncBusy) "Please wait…" else "Pair this device") {
                                        runSyncAction {
                                            require(pairingInput.length == 12) { "Enter the 12-character pairing code." }
                                            val token = syncClient.createDeviceToken()
                                            val snapshot = withContext(Dispatchers.IO) {
                                                AndroidDeviceTokenStore.save(context, token)
                                                try {
                                                    syncClient.redeemPairCode(pairingInput, token, "android")
                                                } catch (error: Exception) {
                                                    AndroidDeviceTokenStore.clear(context)
                                                    throw error
                                                }
                                            }
                                            syncToken = token
                                            syncRevision = snapshot.revision
                                            prefs.edit().putLong("syncRevision", syncRevision).apply()
                                            applySyncPayload(snapshot.payload.toString())
                                            val mergedPayload = buildSyncPayload()
                                            val merged = withContext(Dispatchers.IO) {
                                                syncClient.pushState(token, mergedPayload, snapshot.revision)
                                            }
                                            check(!merged.conflict) { "Cloud data changed during pairing. Use Sync now to merge again." }
                                            syncToken = token
                                            syncRevision = merged.snapshot.revision
                                            prefs.edit().putLong("syncRevision", syncRevision).apply()
                                            pairingInput = ""
                                            "Device paired. Cloud profiles and settings have been imported."
                                        }
                                    }
                                } else {
                                    GradientButton(if (syncBusy) "Please wait…" else "Generate pairing code") {
                                        runSyncAction {
                                            val result = withContext(Dispatchers.IO) {
                                                syncClient.createPairCode(syncToken!!, "android")
                                            }
                                            pairingCode = result.code
                                            "Pairing code generated. It expires in five minutes."
                                        }
                                    }
                                    GradientButton(if (syncBusy) "Please wait…" else "Sync profiles and settings now") {
                                        val token = syncToken ?: return@GradientButton
                                        val localPayload = buildSyncPayload()
                                        val expected = syncRevision
                                        runSyncAction {
                                            val result = withContext(Dispatchers.IO) {
                                                syncClient.pushState(token, localPayload, expected)
                                            }
                                            if (result.conflict) {
                                                applySyncPayload(result.snapshot.payload.toString())
                                                val mergedPayload = buildSyncPayload()
                                                val retry = withContext(Dispatchers.IO) {
                                                    syncClient.pushState(token, mergedPayload, result.snapshot.revision)
                                                }
                                                check(!retry.conflict) { "Another device changed the cloud data. Try syncing again." }
                                                syncRevision = retry.snapshot.revision
                                                prefs.edit().putLong("syncRevision", syncRevision).apply()
                                            } else {
                                                syncRevision = result.snapshot.revision
                                                prefs.edit().putLong("syncRevision", syncRevision).apply()
                                            }
                                            "Profiles and settings synchronized."
                                        }
                                    }
                                    if (pairingCode.isNotBlank()) {
                                        Text("PAIRING CODE", color = Muted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                        Text(pairingCode.chunked(4).joinToString("-"), color = Color.White, fontSize = 23.sp, fontWeight = FontWeight.Bold)
                                        Text("Enter this code on the other device within five minutes.", color = Muted, fontSize = 11.sp)
                                    }
                                    TextButton(onClick = {
                                        runSyncAction {
                                            val token = syncToken ?: error("This device is not paired.")
                                            val revoked = withContext(Dispatchers.IO) {
                                                val result = syncClient.disconnectDevice(token)
                                                if (result) AndroidDeviceTokenStore.clear(context)
                                                result
                                            }
                                            check(revoked) { "The server could not revoke this device." }
                                            syncToken = null
                                            pairingCode = ""
                                            syncRevision = 0L
                                            prefs.edit().remove("syncRevision").apply()
                                            "This device has been disconnected and its server token revoked."
                                        }
                                    }, enabled = !syncBusy) {
                                        Text("Disconnect this device", color = Color(0xFFFF8A9A))
                                    }
                                }
                                Text(syncStatus, color = if (syncStatus.contains("created") || syncStatus.contains("paired") || syncStatus.contains("generated")) Color(0xFF9AF0D1) else Muted, fontSize = 11.sp)
                                Text("The device token is encrypted with Android Keystore. Discord login, tokens and account IDs are not involved.", color = Muted, fontSize = 10.sp, lineHeight = 15.sp)
                            }
                            Panel(stringResource(R.string.rule_behavior_title).uppercase()) {
                                Text(stringResource(R.string.rule_behavior_description), color = Muted, fontSize = 12.sp, lineHeight = 18.sp)
                                Spacer(Modifier.height(10.dp))
                                Text(stringResource(R.string.rule_trigger_label), color = Color(0xFFE18AFF), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                Text(stringResource(R.string.rule_trigger_value), color = Color.White, fontSize = 13.sp)
                                Spacer(Modifier.height(8.dp))
                                Text(stringResource(R.string.rule_action_label), color = Color(0xFFE18AFF), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                Text(stringResource(R.string.rule_action_value), color = Color.White, fontSize = 13.sp)
                            }
                            Panel(stringResource(R.string.automation_status_title).uppercase()) {
                                Text(
                                    stringResource(if (autoTrackDraft) R.string.automation_enabled else R.string.automation_disabled),
                                    color = if (autoTrackDraft) Color(0xFF9AF0D1) else Muted,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(stringResource(R.string.automation_local_note), color = Muted, fontSize = 11.sp, lineHeight = 16.sp)
                            }
                        }
                        "stats" -> {
                            PageHeading(stringResource(R.string.statistics_tab), stringResource(R.string.statistics_description))
                            Panel(stringResource(R.string.now_playing).uppercase()) {
                                Text(track?.title ?: stringResource(R.string.nothing_playing), color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                                Text(track?.artist.orEmpty(), color = Muted, fontSize = 12.sp)
                            }
                            Panel(stringResource(R.string.music_access_title).uppercase()) {
                                Text(stringResource(if (listenerAccess) R.string.music_access_enabled else R.string.music_access_disabled),
                                    color = if (listenerAccess) Color(0xFF9AF0D1) else Color(0xFFFFC58C), fontSize = 14.sp)
                                Text(stringResource(R.string.statistics_not_collected), color = Muted, fontSize = 12.sp)
                            }
                        }
                        else -> {
                            PageHeading(stringResource(R.string.about_tab), "Your presence. Your atmosphere.")
                            Panel(stringResource(R.string.about_tab).uppercase()) {
                                Text(appBrandName, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                                Text(stringResource(R.string.about_description), color = Muted, fontSize = 13.sp, lineHeight = 19.sp)
                                Text("${BuildConfig.VERSION_NAME} • Android 14+", color = Color(0xFFE18AFF), fontSize = 11.sp)
                                Spacer(Modifier.height(10.dp))
                                Text(stringResource(R.string.installations), color = Muted, fontSize = 11.sp)
                                Text(
                                    text = when {
                                        installCountLoading -> stringResource(R.string.installations_loading)
                                        installCount != null -> installCount!!.toString()
                                        else -> stringResource(R.string.installations_unavailable)
                                    },
                                    color = Color(0xFFE18AFF), fontSize = 20.sp, fontWeight = FontWeight.Bold
                                )
                                Spacer(Modifier.height(8.dp))
                                Text(stringResource(R.string.unique_users), color = Muted, fontSize = 11.sp)
                                Text(
                                    text = when {
                                        uniqueDeviceCountLoading -> stringResource(R.string.installations_loading)
                                        uniqueDeviceCount != null -> uniqueDeviceCount!!.toString()
                                        else -> stringResource(R.string.installations_unavailable)
                                    },
                                    color = Color(0xFFE18AFF), fontSize = 20.sp, fontWeight = FontWeight.Bold
                                )
                            }
                            Panel("RICH PRESENCE DIAGNOSTICS", accent = true) {
                                Text(
                                    "Export a small report about Discord connection and button submission. Track titles and artist names are not included.",
                                    color = Muted, fontSize = 11.sp, lineHeight = 16.sp
                                )
                                Spacer(Modifier.height(9.dp))
                                GradientButton("Test button with Playing activity") {
                                    val sent = DiscordPresenceRuntime.testPlayingCompatibility()
                                    diagnosticsExportMessage = if (sent) {
                                        "Playing compatibility test sent. Check the activity from your second Discord account now; the next track update restores Listening."
                                    } else {
                                        "Test unavailable: enable Rich Presence and start playback first."
                                    }
                                }
                                Spacer(Modifier.height(7.dp))
                                GradientButton("Export diagnostics") {
                                    pendingDiagnosticsText = PresenceDiagnostics.createReport(
                                        appVersion = BuildConfig.VERSION_NAME,
                                        versionCode = BuildConfig.VERSION_CODE,
                                        packageName = context.packageName,
                                        sdkAvailable = BuildConfig.DISCORD_SOCIAL_SDK_AVAILABLE,
                                        presenceEnabled = discordPresenceEnabled,
                                        hasTrack = track != null,
                                        isPlaying = track?.isPlaying == true,
                                        sourcePackage = track?.packageName.orEmpty(),
                                        lastError = DiscordPresenceRuntime.lastError().orEmpty(),
                                        nativeSdkResult = DiscordPresenceRuntime.lastNativeResult().orEmpty(),
                                        runtimeState = DiscordPresenceRuntime.diagnosticsState()
                                    )
                                    createDiagnosticsLauncher.launch("$appBrandName-diagnostics.txt")
                                }
                                if (diagnosticsExportMessage.isNotBlank()) {
                                    Text(diagnosticsExportMessage, color = Color(0xFF9AF0D1), fontSize = 11.sp)
                                }
                            }
                            Panel(stringResource(R.string.connect_with_us).uppercase(), accent = true) {
                                Text(stringResource(R.string.connect_with_us_description), color = Muted, fontSize = 12.sp, lineHeight = 17.sp)
                                Spacer(Modifier.height(8.dp))
                                GradientButton(stringResource(R.string.contact_me_telegram)) {
                                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://t.me/+79871360335"))
                                    context.startActivity(intent)
                                }
                                GradientButton(stringResource(R.string.join_community_discord)) {
                                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://discord.gg/rYqGXWRbfJ"))
                                    context.startActivity(intent)
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    }
                }
                BottomNavigation(page = page, onSelect = { page = it })
            }
        }
    }
    ReleaseUpdatePrompt()

    if (deleteTarget != null) {
        val target = deleteTarget!!
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text(stringResource(R.string.delete_profile), color = Color.White) },
            text = { Text(stringResource(R.string.delete_profile_confirmation, target), color = Muted) },
            confirmButton = {
                TextButton(onClick = {
                    val updated = profileNames - target
                    val nextActive = if (activeProfile == target) updated.firstOrNull().orEmpty() else activeProfile
                    prefs.edit().remove("profile:" + target)
                        .putStringSet("profiles", updated.toSet())
                        .putString("activeProfile", nextActive)
                        .apply()
                    profileNames = updated
                    activeProfile = nextActive
                    if (profileName == target) {
                        profileName = nextActive
                        saved = false
                    }
                    deleteTarget = null
                }) {
                    Text(stringResource(R.string.delete_profile), color = Color(0xFFFF8A9A))
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) {
                    Text(stringResource(R.string.cancel), color = Muted)
                }
            },
            containerColor = Deep,
            titleContentColor = Color.White,
            textContentColor = Muted
        )
    }
    if (renameTarget != null) {
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text(stringResource(R.string.rename_profile), color = Color.White) },
            text = {
                OutlinedTextField(
                    value = renameValue,
                    onValueChange = { renameValue = it },
                    label = { Text(stringResource(R.string.profile_name_field)) },
                    singleLine = true,
                    colors = fieldColors()
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val oldName = renameTarget!!
                    val newName = renameValue.trim()
                    if (newName.isNotBlank() && (newName == oldName || newName !in profileNames)) {
                        val json = prefs.getString("profile:" + oldName, null)
                        if (json != null) {
                            val updated = (profileNames - oldName + newName).sorted()
                            val editor = prefs.edit().remove("profile:" + oldName).putString("profile:" + newName, json)
                                .putStringSet("profiles", updated.toSet())
                            if (activeProfile == oldName) {
                                editor.putString("activeProfile", newName)
                                activeProfile = newName
                            }
                            editor.apply()
                            if (profileName == oldName) profileName = newName
                            profileNames = updated
                        }
                    }
                    renameTarget = null
                }) { Text(stringResource(R.string.rename_profile), color = Color(0xFFE8B7FF)) }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) { Text(stringResource(R.string.cancel), color = Muted) }
            },
            containerColor = Deep,
            titleContentColor = Color.White,
            textContentColor = Muted
        )
    }
}



private data class AvailableRelease(
    val version: String,
    val versionCode: Int,
    val pageUrl: String
)

@Composable
private fun ReleaseUpdatePrompt() {
    val context = LocalContext.current
    var availableRelease by remember { mutableStateOf<AvailableRelease?>(null) }

    LaunchedEffect(Unit) {
        if (BuildConfig.BUILD_TYPE == "release") {
            val latest = withContext(Dispatchers.IO) { fetchLatestStableRelease() }
            if (latest != null && latest.versionCode > BuildConfig.VERSION_CODE) {
                availableRelease = latest
            }
        }
    }

    availableRelease?.let { release ->
        AlertDialog(
            onDismissRequest = { availableRelease = null },
            title = { Text(stringResource(R.string.update_available_title), color = Color.White) },
            text = {
                Text(
                    stringResource(R.string.update_available_message, release.version),
                    color = Muted
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    availableRelease = null
                    runCatching {
                        context.startActivity(
                            Intent(Intent.ACTION_VIEW, Uri.parse(release.pageUrl))
                        )
                    }
                }) {
                    Text(stringResource(R.string.update_now), color = Color(0xFFE8B7FF))
                }
            },
            dismissButton = {
                TextButton(onClick = { availableRelease = null }) {
                    Text(stringResource(R.string.update_later), color = Muted)
                }
            },
            containerColor = Deep,
            titleContentColor = Color.White,
            textContentColor = Muted
        )
    }
}

private suspend fun fetchLatestStableRelease(): AvailableRelease? = withContext(Dispatchers.IO) {
    val connection = (java.net.URL("https://api.github.com/repos/RbxArty/R.MusEnce/releases/latest")
        .openConnection() as java.net.HttpURLConnection)
    try {
        connection.requestMethod = "GET"
        connection.connectTimeout = 7000
        connection.readTimeout = 7000
        connection.useCaches = false
        connection.setRequestProperty("Cache-Control", "no-cache")
        connection.setRequestProperty("Pragma", "no-cache")
        connection.setRequestProperty("Accept", "application/vnd.github+json")
        connection.setRequestProperty("User-Agent", "R.MusEnce-Android")
        if (connection.responseCode != java.net.HttpURLConnection.HTTP_OK) return@withContext null

        val json = org.json.JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
        if (json.optBoolean("draft", true) || json.optBoolean("prerelease", true)) return@withContext null
        val version = json.optString("tag_name").takeIf { it.isNotBlank() } ?: return@withContext null
        val versionCode = Regex("\\d+").findAll(version).lastOrNull()
            ?.value?.toIntOrNull() ?: return@withContext null
        val pageUrl = json.optString("html_url").takeIf { it.startsWith("https://github.com/") }
            ?: return@withContext null
        val assets = json.optJSONArray("assets") ?: return@withContext null
        val apkUrl = (0 until assets.length())
            .mapNotNull { assets.optJSONObject(it) }
            .firstOrNull { it.optString("name") == "R.MusEnce.apk" }
            ?.optString("browser_download_url")
            ?.takeIf { it.startsWith("https://") }
            ?: return@withContext null

        AvailableRelease(version, versionCode, pageUrl)
    } catch (_: Exception) {
        null
    } finally {
        connection.disconnect()
    }
}

private fun ensureProfileMetadata(
    prefs: android.content.SharedPreferences,
    name: String,
    rawJson: String,
    deviceId: String
): org.json.JSONObject {
    val data = org.json.JSONObject(rawJson)
    var changed = false
    if (data.optString("profileId").isBlank()) {
        data.put("profileId", UUID.randomUUID().toString())
        changed = true
    }
    if (!data.has("schemaVersion")) {
        data.put("schemaVersion", 1)
        changed = true
    }
    if (!data.has("revision")) {
        data.put("revision", 1L)
        changed = true
    }
    if (!data.has("updatedAtEpochMs")) {
        data.put("updatedAtEpochMs", System.currentTimeMillis())
        changed = true
    }
    if (data.optString("modifiedByDeviceId").isBlank()) {
        data.put("modifiedByDeviceId", deviceId)
        changed = true
    }
    if (changed) prefs.edit().putString("profile:" + name, data.toString()).apply()
    return data
}

@Composable
private fun PageHeading(title: String, subtitle: String) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, color = Color.White, fontSize = 25.sp, fontWeight = FontWeight.Bold)
        Text(subtitle, color = Muted, fontSize = 12.sp)
    }
}

@Composable
private fun BottomNavigation(page: String, onSelect: (String) -> Unit) {
    Row(Modifier.fillMaxWidth()
        .background(diagonal(listOf(Color(0xFF27103E), Color(0xFF1A102B), Color(0xFF3B102E))), RoundedCornerShape(22.dp))
        .border(1.dp, diagonal(listOf(Violet, Magenta, Red)), RoundedCornerShape(22.dp))
        .padding(horizontal = 3.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        BottomItem("⌂", stringResource(R.string.home_tab), "home", page, Modifier.weight(1f), onSelect)
        BottomItem("▣", stringResource(R.string.profiles_tab), "profiles", page, Modifier.weight(1f), onSelect)
        BottomItem("▥", stringResource(R.string.statistics_tab), "stats", page, Modifier.weight(1f), onSelect)
        BottomItem("ⓘ", stringResource(R.string.about_tab), "about", page, Modifier.weight(1f), onSelect)
    }
}

@Composable
private fun BottomItem(icon: String, label: String, target: String, page: String, modifier: Modifier, onSelect: (String) -> Unit) {
    Column(modifier.clip(RoundedCornerShape(16.dp))
        .background(if (page == target) diagonal(listOf(Violet, Magenta, Red)) else Brush.linearGradient(listOf(Color.Transparent, Color.Transparent)))
        .clickable { onSelect(target) }.padding(vertical = 7.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(icon, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
        Text(label, color = if (page == target) Color.White else Muted, fontSize = 9.sp)
    }
}

private fun formatTrackTime(milliseconds: Long): String {
    val totalSeconds = milliseconds.coerceAtLeast(0L) / 1000L
    return "%d:%02d".format(totalSeconds / 60L, totalSeconds % 60L)
}

@Composable
private fun PageButton(label: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Button(onClick = onClick, modifier = modifier, shape = RoundedCornerShape(15.dp),
        colors = ButtonDefaults.buttonColors(containerColor = if (selected) Violet else Color.Transparent),
        elevation = ButtonDefaults.buttonElevation(defaultElevation = if (selected) 4.dp else 0.dp)) {
        Text(label, color = Color.White, fontSize = 12.sp)
    }
}

@Composable
private fun Panel(title: String, accent: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth()
        .background(if (accent) diagonal(listOf(Color(0xCC30104F), Glass, Color(0xCC4A1238))) else diagonal(listOf(Color(0xCC211632), Glass, Color(0xCC29132C))), RoundedCornerShape(24.dp))
        .border(1.dp, diagonal(listOf(Violet.copy(alpha = .62f), Magenta.copy(alpha = .38f), Red.copy(alpha = .52f))), RoundedCornerShape(24.dp))
        .padding(18.dp)) {
        Text(title, color = Muted, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
        Spacer(Modifier.height(12.dp))
        content()
    }
}

@Composable
private fun GradientButton(label: String, onClick: () -> Unit) {
    Button(onClick = onClick, colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent),
        shape = RoundedCornerShape(15.dp), modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
            .background(diagonal(listOf(Violet, Magenta, Red)), RoundedCornerShape(15.dp))) {
        Text(label, color = Color.White, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun EditorField(label: String, value: String, onValueChange: (String) -> Unit) {
    OutlinedTextField(value = value, onValueChange = onValueChange, label = { Text(label) },
        modifier = Modifier.fillMaxWidth(), singleLine = true, shape = RoundedCornerShape(16.dp), colors = fieldColors())
}

@Composable
private fun ImageKeyPreview(value: String) {
    Box(Modifier.size(58.dp).background(diagonal(listOf(Violet.copy(alpha = .45f), Magenta.copy(alpha = .3f), Red.copy(alpha = .3f))), RoundedCornerShape(13.dp))
        .border(1.dp, Magenta.copy(alpha = .48f), RoundedCornerShape(13.dp)), contentAlignment = Alignment.Center) {
        Text(value.take(7), color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun FeatureCard(title: String, description: String, symbol: String, tag: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().background(diagonal(listOf(Color(0xCC28133C), Color(0xCC171126), Color(0xCC3B122D))), RoundedCornerShape(21.dp))
        .border(1.dp, diagonal(listOf(Violet.copy(alpha = .55f), Magenta.copy(alpha = .35f), Red.copy(alpha = .45f))), RoundedCornerShape(21.dp))
        .clickable(onClick = onClick).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.background(diagonal(listOf(Violet, Magenta, Red)), RoundedCornerShape(15.dp)).padding(13.dp)) {
            Text(symbol, color = Color.White, fontSize = 22.sp)
        }
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            Text(title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(3.dp))
            Text(description, color = Muted, fontSize = 11.sp)
        }
        Text("$tag  ›", color = Color(0xFFFF8AE5), fontSize = 9.sp, fontWeight = FontWeight.Bold)
    }
}
