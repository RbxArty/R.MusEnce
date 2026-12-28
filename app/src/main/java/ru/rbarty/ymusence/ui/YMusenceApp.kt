package ru.rbarty.ymusence.ui

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import ru.rbarty.ymusence.InstallCounter
import ru.rbarty.ymusence.sync.AndroidAccountSessionStore
import ru.rbarty.ymusence.media.ListeningStatsStore
import ru.rbarty.ymusence.media.PersonalMediaLibraryScreen
import ru.rbarty.ymusence.media.PersonalMediaLibraryStore
import ru.rbarty.ymusence.media.syncPersonalMediaLibrary
import ru.rbarty.ymusence.media.PersonalLibraryPlaybackController
import ru.rbarty.ymusence.media.PersonalLibraryMiniPlayer
import ru.rbarty.ymusence.media.PersonalLibraryFullPlayerScreen
import ru.rbarty.ymusence.media.OnlineMusicSearchScreen
import ru.rbarty.ymusence.media.MusicArtworkPlaceholder
import ru.rbarty.ymusence.shared.SupabaseAccountClient
import ru.rbarty.ymusence.shared.SupabaseRequestException
import ru.rbarty.ymusence.shared.UserSettingsConflictException
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.togetherWith
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.scaleIn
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
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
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
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.sp
import ru.rbarty.ymusence.BuildConfig
import ru.rbarty.ymusence.R
import ru.rbarty.ymusence.media.MusicSessionState
import ru.rbarty.ymusence.presence.DiscordPresenceMapper
import ru.rbarty.ymusence.presence.DiscordPresenceRuntime
import ru.rbarty.ymusence.presence.PresenceDiagnostics
import ru.rbarty.ymusence.presence.AppDiagnostics
import java.util.UUID
import java.security.MessageDigest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay

// Avoid overlapping cloud-history cycles when lifecycle/resume effects restart.
private val listeningHistorySyncLock = java.util.concurrent.atomic.AtomicBoolean(false)

internal val LocalCosmicGradient = compositionLocalOf {
    listOf(Color(0xFF842BFF), Color(0xFFE000B8), Color(0xFFFF244D))
}
internal val LocalAppearance = compositionLocalOf { "cosmic" }
internal val LocalCurrentPage = compositionLocalOf { "home" }
internal val LocalPlayerVisualizerEnabled = compositionLocalOf { true }
private val Night: Color @Composable get() = when (LocalAppearance.current) { "light" -> Color(0xFFF7F7F8); "dark" -> Color(0xFF111113); else -> Color(0xFF07040F) }
internal val Deep: Color @Composable get() = when (LocalAppearance.current) { "light" -> Color(0xFFFFFFFF); "dark" -> Color(0xFF252529); else -> Color(0xFF10091F) }
internal val Foreground: Color @Composable get() = when (LocalAppearance.current) { "light" -> Color(0xFF19191B); "dark" -> Color(0xFFF4F4F5); else -> Color.White }
private val Violet = Color(0xFF842BFF)
private val Purple = Color(0xFF6415D9)
private val Magenta = Color(0xFFE000B8)
private val Red = Color(0xFFFF244D)
internal val Muted: Color @Composable get() = when (LocalAppearance.current) { "light" -> Color(0xFF66666B); "dark" -> Color(0xFFB5B5BB); else -> Color(0xFFB9A6D0) }
internal val AccentText: Color @Composable get() = MaterialTheme.colorScheme.primary
internal val SuccessText: Color @Composable get() = when (LocalAppearance.current) { "light" -> Color(0xFF16734D); "dark" -> Color(0xFF8FE5C3); else -> Color(0xFF9AF0D1) }
internal val WarningText: Color @Composable get() = when (LocalAppearance.current) { "light" -> Color(0xFF925000); "dark" -> Color(0xFFF0C48C); else -> Color(0xFFFFC58C) }
internal val Glass: Color @Composable get() = when (LocalAppearance.current) { "light" -> Color(0xFFF1F1F2); "dark" -> Color(0xFF303034); else -> Color(0xCC171024) }
@Composable
internal fun surfaceGradient(colors: List<Color>): Brush = if (LocalAppearance.current == "cosmic") diagonal(colors) else diagonal(listOf(Glass, Deep, Glass))
@Composable
internal fun standardThemeOutline(): Brush = if (LocalAppearance.current == "cosmic") diagonal(listOf(Violet, Magenta, Red)) else {
    val edge = if (LocalAppearance.current == "light") Color(0xFFD8D8DC) else Color(0xFF3B3B40)
    Brush.linearGradient(listOf(edge, edge))
}

private fun parseThemeColor(raw: String): Long? {
    val hex = raw.trim().removePrefix("#")
    val value = runCatching {
        when (hex.length) {
            6 -> 0xFF000000L or hex.toLong(16)
            8 -> hex.toLong(16)
            else -> return null
        }
    }.getOrNull() ?: return null
    return value.takeIf { (it ushr 24) > 0L }
}

private fun themeColorHex(value: Long): String =
    "#" + java.lang.Long.toHexString(value).takeLast(8).uppercase().padStart(8, '0')

private fun accentForeground(accent: Color): Color =
    if (accent.red * 0.299f + accent.green * 0.587f + accent.blue * 0.114f > 0.58f) Color.Black else Color.White

private fun appearanceColorScheme(appearance: String, accent: Color): ColorScheme = when (appearance) {
    "light" -> lightColorScheme(
        primary = accent,
        onPrimary = accentForeground(accent),
        primaryContainer = accent.copy(alpha = 0.16f),
        onPrimaryContainer = accentForeground(accent),
        secondary = accent,
        onSecondary = accentForeground(accent),
        tertiary = accent,
        onTertiary = accentForeground(accent),
        background = Color(0xFFF7F7F8),
        surface = Color.White,
        surfaceVariant = Color(0xFFF1F1F2),
        onBackground = Color(0xFF19191B),
        onSurface = Color(0xFF19191B),
        onSurfaceVariant = Color(0xFF66666B)
    )
    "dark" -> darkColorScheme(
        primary = accent,
        onPrimary = accentForeground(accent),
        primaryContainer = accent.copy(alpha = 0.28f),
        onPrimaryContainer = accentForeground(accent),
        secondary = accent,
        onSecondary = accentForeground(accent),
        tertiary = accent,
        onTertiary = accentForeground(accent),
        background = Color(0xFF111113),
        surface = Color(0xFF252529),
        surfaceVariant = Color(0xFF303034),
        onBackground = Color(0xFFF4F4F5),
        onSurface = Color(0xFFF4F4F5),
        onSurfaceVariant = Color(0xFFB5B5BB)
    )
    else -> darkColorScheme(
        primary = Color(0xFF9A35FF),
        onPrimary = Color.White,
        primaryContainer = Color(0xFF42136F),
        onPrimaryContainer = Color(0xFFF2DFFF),
        secondary = Color(0xFFE000B8),
        onSecondary = Color.White,
        tertiary = Color(0xFFFF244D),
        onTertiary = Color.White,
        background = Color(0xFF07040F),
        surface = Color(0xFF171024),
        surfaceVariant = Color(0xFF2A1739),
        onBackground = Color(0xFFFFF8FF),
        onSurface = Color(0xFFFFF8FF),
        onSurfaceVariant = Color(0xFFB9A6D0)
    )
}

private const val LEGAL_DOCUMENT_VERSION = "1.1"
private const val GOOGLE_LOGIN_PROMPT_VERSION = "2"
private const val PRIVACY_POLICY_URL = "https://rbxarty.github.io/R.MusEnce/privacy.html"
private const val TERMS_OF_USE_URL = "https://rbxarty.github.io/R.MusEnce/terms.html"
private const val LICENSE_URL = "https://rbxarty.github.io/R.MusEnce/license.html"

@Composable
private fun diagonal(colors: List<Color>): Brush {
    val resolvedColors = if (LocalAppearance.current == "cosmic") {
        val custom = LocalCosmicGradient.current
        colors.mapIndexed { index, original ->
            custom[index.coerceAtMost(custom.lastIndex)].copy(alpha = original.alpha)
        }
    } else colors
    return Brush.linearGradient(
        colors = resolvedColors,
        start = Offset.Zero,
        end = Offset(900f, 900f)
    )
}

@Composable
private fun GradientColorField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    color: Long
) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier.weight(1f),
            singleLine = true,
            label = { Text(label) },
            colors = fieldColors()
        )
        Box(
            Modifier.size(34.dp).clip(CircleShape)
                .background(Color(color.toInt()))
                .border(1.dp, standardThemeOutline(), CircleShape)
        )
    }
}

@Composable
private fun fieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = Foreground,
    unfocusedTextColor = Foreground,
    focusedBorderColor = MaterialTheme.colorScheme.primary,
    unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.72f),
    focusedLabelColor = MaterialTheme.colorScheme.primary,
    unfocusedLabelColor = Muted,
    cursorColor = MaterialTheme.colorScheme.primary
)

@Composable
fun YMusenceApp(listenerAccess: Boolean, authCallbackVersion: Int, onOpenNotificationSettings: () -> Unit) {
    val context = LocalContext.current
    val systemDensity = LocalDensity.current
    val typographyPrefs = remember(context) { context.getSharedPreferences("app_typography", Context.MODE_PRIVATE) }
    val playerPrefs = remember(context) { context.getSharedPreferences("player_preferences", Context.MODE_PRIVATE) }
    var visualizerEnabled by remember { mutableStateOf(playerPrefs.getBoolean("visualizer_enabled", true)) }
    var selectedFontId by remember {
        val savedFamily = typographyPrefs.getString("family", "inter")
        mutableStateOf(
            when (savedFamily) {
                // Migrate old near-identical presets to the new visibly distinct families.
                "space_grotesk", "manrope", "onest", "ibm_plex_sans" -> "modern"
                "rubik" -> "sakura"
                "nunito" -> "jellybean"
                "monospace" -> "mainframe"
                "system", "inter", "modern", "tempo", "sakura", "jellybean", "8bit", "mainframe",
                "journal", "headbang", "serif", "yandex_music" -> savedFamily
                else -> "inter"
            }
        )
    }
    var fontSizePercent by remember { mutableIntStateOf(typographyPrefs.getInt("size_percent", 100).coerceIn(80, 140)) }
    val appFontScale = fontSizePercent / 100f
    val selectedFontFamily = remember(selectedFontId) { appFontFamily(selectedFontId) }
    val effectiveFontScale = systemDensity.fontScale * appFontScale
    val largeFontScale = effectiveFontScale >= 1.1f
    val themePrefs = remember(context) { context.getSharedPreferences("appearance", Context.MODE_PRIVATE) }
    val localeManager = remember(context) { context.getSystemService(android.app.LocaleManager::class.java) }
    var selectedLanguage by remember {
        mutableStateOf(localeManager.applicationLocales.toLanguageTags().ifBlank { "system" })
    }
    var selectedTheme by remember {
        mutableStateOf(
            themePrefs.getString("theme", "system")
                ?.takeIf { it in setOf("system", "light", "dark", "cosmic") }
                ?: "system"
        )
    }
    var lightAccent by remember { val stored = themePrefs.getLong("lightAccent", 0xFF000000L); mutableLongStateOf(if (stored == 0xFFFFFFFFL) 0xFF7135C8L else stored) }
    var darkAccent by remember { val stored = themePrefs.getLong("darkAccent", 0xFF9A35FFL); mutableLongStateOf(if (stored == 0xFFB38AFFL || stored == 0xFF000000L) 0xFF9A35FFL else stored) }
    var lightAccentInput by remember { mutableStateOf(themeColorHex(lightAccent)) }
    var darkAccentInput by remember { mutableStateOf(themeColorHex(darkAccent)) }
    var gradientStartColor by remember { mutableLongStateOf(themePrefs.getLong("gradient_start", 0xFF842BFFL)) }
    var gradientMiddleColor by remember { mutableLongStateOf(themePrefs.getLong("gradient_middle", 0xFFE000B8L)) }
    var gradientEndColor by remember { mutableLongStateOf(themePrefs.getLong("gradient_end", 0xFFFF244DL)) }
    var gradientStartInput by remember { mutableStateOf(themeColorHex(gradientStartColor)) }
    var gradientMiddleInput by remember { mutableStateOf(themeColorHex(gradientMiddleColor)) }
    var gradientEndInput by remember { mutableStateOf(themeColorHex(gradientEndColor)) }
    val accentPalette = listOf(0xFF7135C8L, 0xFF2563EBL, 0xFF0891B2L, 0xFF0F8A63L, 0xFF946200L, 0xFFDC4B24L, 0xFFCF3348L, 0xFFCA3185L, 0xFF000000L, 0xFFFFFFFFL)
    val effectiveTheme = when (selectedTheme) {
        "system" -> if (androidx.compose.foundation.isSystemInDarkTheme()) "dark" else "light"
        else -> selectedTheme
    }
    val effectiveAccent = when (effectiveTheme) {
        "light" -> Color(lightAccent.toInt())
        "dark" -> Color(darkAccent.toInt())
        else -> Color(gradientStartColor.toInt())
    }
    CompositionLocalProvider(
        LocalAppearance provides effectiveTheme,
        LocalCosmicGradient provides listOf(
            Color(gradientStartColor.toInt()),
            Color(gradientMiddleColor.toInt()),
            Color(gradientEndColor.toInt())
        ),
        LocalPlayerVisualizerEnabled provides visualizerEnabled,
        LocalDensity provides Density(systemDensity.density, effectiveFontScale)
    ) {
    MaterialTheme(
        colorScheme = appearanceColorScheme(effectiveTheme, effectiveAccent),
        typography = appTypography(selectedFontFamily)
    ) {
    var page by remember { mutableStateOf("home") }
    var selectedWrappedYear by remember { mutableIntStateOf(java.time.LocalDate.now().year - 1) }
    val pageHistory = remember { mutableStateListOf<String>() }
    fun navigateToPage(target: String) {
        if (target == page) return
        if (target == "home") {
            pageHistory.clear()
            page = "home"
            return
        }

        // Treat destinations already in the back stack as a return to that
        // existing screen, rather than pushing a duplicate copy of it.
        // This keeps global shortcuts (for example the Settings header button)
        // from creating loops such as Settings -> Personalization -> Settings.
        val existingIndex = pageHistory.indexOfLast { it == target }
        if (existingIndex >= 0) {
            while (pageHistory.size > existingIndex) {
                pageHistory.removeAt(pageHistory.lastIndex)
            }
        } else {
            pageHistory.add(page)
        }
        page = target
    }
    fun navigateBack() {
        if (pageHistory.isEmpty()) { page = "home"; return }
        page = pageHistory.removeAt(pageHistory.lastIndex)
        if (page == "home") pageHistory.clear()
    }
    BackHandler(enabled = page != "home") { navigateBack() }
    var installCount by remember { mutableStateOf<Long?>(null) }
    var uniqueDeviceCount by remember { mutableStateOf<Long?>(null) }
    var installCountLoading by remember { mutableStateOf(true) }
    var uniqueDeviceCountLoading by remember { mutableStateOf(true) }
    var statsRefreshing by remember { mutableStateOf(false) }
    var manualStatsRefreshRequested by remember { mutableStateOf(false) }
    var statsRefreshKey by remember { mutableIntStateOf(0) }
    var menuExpanded by remember { mutableStateOf(false) }
    var accountMenuExpanded by remember { mutableStateOf(false) }
    var googleAvatar by remember { mutableStateOf<Bitmap?>(null) }
    val accountClient = remember { SupabaseAccountClient() }
    // Keep account jobs alive across Compose recomposition and external OAuth activity switches.
    val accountScope = (context as? ComponentActivity)?.lifecycleScope
    var accountSession by remember { mutableStateOf(AndroidAccountSessionStore.load(context)) }
    var accountBusy by remember { mutableStateOf(false) }
    var cloudSyncFailureNotifiedForUser by remember { mutableStateOf("") }
    var accountMessage by remember { mutableStateOf("") }
    var topNotice by remember { mutableStateOf("") }
    fun showAccountNotice(message: String) { accountMessage = message; topNotice = message }
    fun showAccountFailure(fallback: String, error: Exception) {
        val technicalDetails = (error as? SupabaseRequestException)?.message
            ?: "${error.javaClass.simpleName}: ${error.message.orEmpty().take(240)}"
        val safeDetails = technicalDetails
            .replace(Regex("(?i)(bearer\\s+)[A-Za-z0-9._~+/-]+=*"), "$1[redacted]")
            .replace(Regex("(?i)(apikey|access_token|refresh_token|authorization)[=: ]+[^\\s,;]+"), "$1=[redacted]")
            .take(700)
        showAccountNotice("$fallback\n$safeDetails")
    }
    LaunchedEffect(accountMessage) {
        if (accountMessage.isNotBlank()) { delay(3_000); accountMessage = "" }
    }
    LaunchedEffect(topNotice) {
        if (topNotice.isNotBlank()) { delay(3_000); topNotice = "" }
    }
    var resumeSignal by remember { mutableIntStateOf(0) }
    val track by MusicSessionState.track.collectAsState()
    val libraryPlayback = remember(context) { PersonalLibraryPlaybackController(context) }
    val libraryPlaybackState by libraryPlayback.state.collectAsState()
    // The notification Stop action also clears the shared playback state.
    // Return from the full player automatically so the library is immediately visible.
    LaunchedEffect(page, libraryPlaybackState == null) {
        if (page == "player" && libraryPlaybackState == null) {
            if (pageHistory.lastOrNull() == "library") navigateBack()
            else navigateToPage("library")
        }
    }
    DisposableEffect(libraryPlayback) {
        onDispose { libraryPlayback.release() }
    }
    val appBrandName = BuildConfig.APP_DISPLAY_NAME
    val activity = context as? Activity
    val prefs = remember(context) { context.getSharedPreferences("presence_draft", Context.MODE_PRIVATE) }
    var legalConsentAccepted by remember { mutableStateOf(prefs.getString("legal_consent_version", "") == LEGAL_DOCUMENT_VERSION) }
    var showGoogleLoginPrompt by remember { mutableStateOf(false) }
    var showMusicAccessDialog by remember { mutableStateOf(false) }
    var musicAccessPromptDismissedThisSession by remember { mutableStateOf(false) }
    var acceptPrivacyPolicy by remember { mutableStateOf(false) }
    var acceptTermsOfUse by remember { mutableStateOf(false) }
    val openLegalDocument: (String) -> Unit = { url ->
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
    }
    val powerManager = remember(context) { context.getSystemService(Context.POWER_SERVICE) as PowerManager }
    var batteryOptimizationIgnored by remember {
        mutableStateOf(powerManager.isIgnoringBatteryOptimizations(context.packageName))
    }
    var showBackgroundDialog by remember {
        mutableStateOf(
            legalConsentAccepted &&
                (accountSession != null || prefs.getBoolean("google_login_prompt_shown", false)) &&
                !prefs.getBoolean("background_permission_prompt_shown", false)
        )
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                batteryOptimizationIgnored = powerManager.isIgnoringBatteryOptimizations(context.packageName)
                resumeSignal++
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    // The local statistics store is initialized synchronously by MainActivity
    // before Compose starts, so tracking never depends on Google sign-in or tab navigation.
    var collectStatistics by remember { mutableStateOf(prefs.getBoolean("collect_statistics", true)) }
    LaunchedEffect(track, collectStatistics) {
        ListeningStatsStore.setCollectionEnabled(collectStatistics)
        if (collectStatistics) ListeningStatsStore.record(track)
    }

    LaunchedEffect(legalConsentAccepted, accountSession) {
        if (!legalConsentAccepted) return@LaunchedEffect
        val loginPromptShown = prefs.getString("google_login_prompt_version", "") == GOOGLE_LOGIN_PROMPT_VERSION
        val backgroundPromptShown = prefs.getBoolean("background_permission_prompt_shown", false)
        if (accountSession == null && !loginPromptShown) {
            prefs.edit().putString("google_login_prompt_version", GOOGLE_LOGIN_PROMPT_VERSION).apply()
            showBackgroundDialog = false
            showGoogleLoginPrompt = true
        } else if (!backgroundPromptShown && !showGoogleLoginPrompt) {
            showBackgroundDialog = true
        }
    }

    // Ask for Android media-session access after the legal, account, and battery prompts.
    // Notification-listener access is a special system setting, not a runtime permission.
    LaunchedEffect(legalConsentAccepted, listenerAccess, accountSession, showGoogleLoginPrompt, showBackgroundDialog) {
        if (listenerAccess) {
            showMusicAccessDialog = false
            return@LaunchedEffect
        }
        if (!legalConsentAccepted || musicAccessPromptDismissedThisSession ||
            showGoogleLoginPrompt || showBackgroundDialog) return@LaunchedEffect
        val loginPromptHandled = accountSession != null ||
            prefs.getString("google_login_prompt_version", "") == GOOGLE_LOGIN_PROMPT_VERSION
        val backgroundPromptHandled = prefs.getBoolean("background_permission_prompt_shown", false)
        if (loginPromptHandled && backgroundPromptHandled) showMusicAccessDialog = true
    }

    LaunchedEffect(resumeSignal, authCallbackVersion) {
        val authPrefs = context.getSharedPreferences("rmusence_oauth", Context.MODE_PRIVATE)
        val callbackError = authPrefs.getString("callback_error", null)
        if (!callbackError.isNullOrBlank()) {
            showAccountNotice(context.getString(R.string.account_sign_in_failed))
            authPrefs.edit().remove("callback_error").apply()
        }
        val pendingCode = authPrefs.getString("pending_code", null)
        val verifier = authPrefs.getString("pkce_verifier", null)
        if (!pendingCode.isNullOrBlank() && !verifier.isNullOrBlank()) {
            accountBusy = true
            AppDiagnostics.record("auth", "oauth_exchange_started")
            showAccountNotice(context.getString(R.string.account_signing_in))
            try {
                val session = withContext(Dispatchers.IO) {
                    accountClient.exchangeAuthorizationCode(pendingCode, verifier)
                }
                // Persist the valid Google session before optional account-statistics calls.
                // A missing/unavailable global-counter RPC must never invalidate sign-in.
                AndroidAccountSessionStore.save(context, session)
                accountSession = session
                AppDiagnostics.record("auth", "oauth_exchange_succeeded")
                withContext(Dispatchers.IO) {
                    runCatching { accountClient.registerGlobalUser(session) }
                        .onFailure { error ->
                            AppDiagnostics.record(
                                "auth",
                                "global_user_registration_failed",
                                "exception=${error.javaClass.simpleName}"
                            )
                        }
                }
                val localStats = ListeningStatsStore.snapshotFor("all")
                // Check the tiny version column first. Do not download the full
                // history blob merely to discover that this device already has data.
                val cloudVersion = withContext(Dispatchers.IO) {
                    accountClient.loadListeningHistoryUpdatedAt(session)
                }
                val cloudDayVersions = withContext(Dispatchers.IO) {
                    accountClient.loadListeningHistoryDayVersions(session)
                }
                val hasCloudHistory = !cloudVersion.isNullOrBlank() || cloudDayVersions.isNotEmpty()
                val localHasHistory = localStats.timeMs > 0L || localStats.plays > 0
                if (!hasCloudHistory) {
                    if (localHasHistory) {
                        val localHistory = withContext(Dispatchers.IO) { ListeningStatsStore.exportHistoryJson() }
                        withContext(Dispatchers.IO) { accountClient.saveListeningHistoryAsDays(session, localHistory) }
                        context.getSharedPreferences("rmusence_cloud_sync", Context.MODE_PRIVATE)
                            .edit().putBoolean("enabled:${session.userId}", true).apply()
                    }
                    showAccountNotice(context.getString(R.string.account_signed_in))
                } else if (!localHasHistory) {
                    val cloudHistory = withContext(Dispatchers.IO) {
                        accountClient.loadListeningHistory(session)
                    }
                    val restored = !cloudHistory.isNullOrBlank() &&
                        ListeningStatsStore.importHistoryJson(cloudHistory)
                    if (restored) context.getSharedPreferences("rmusence_cloud_sync", Context.MODE_PRIVATE)
                        .edit().putBoolean("enabled:${session.userId}", true).apply()
                    showAccountNotice(context.getString(if (restored) R.string.account_restored else R.string.account_sync_failed))
                } else {
                    // Preserve the explicit first-device conflict choice. Background
                    // sync remains disabled until the user chooses the source of truth.
                    showAccountNotice(context.getString(R.string.account_choose_sync))
                }
            } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                AppDiagnostics.record("auth", "oauth_exchange_failed", "exception=${error.javaClass.simpleName}")
                showAccountNotice(context.getString(R.string.account_sign_in_failed))
            } finally {
                AppDiagnostics.record("auth", "oauth_exchange_finished")
                authPrefs.edit().remove("pending_code").remove("pkce_verifier").apply()
                accountBusy = false
            }
        }
    }
    LaunchedEffect(accountSession?.avatarUrl) {
        val avatarUrl = accountSession?.avatarUrl
        googleAvatar = if (avatarUrl.isNullOrBlank()) null else withContext(Dispatchers.IO) {
            runCatching {
                val connection = java.net.URL(avatarUrl).openConnection()
                connection.connectTimeout = 7000
                connection.readTimeout = 7000
                connection.getInputStream().use { BitmapFactory.decodeStream(it) }
            }.getOrNull()
        }
    }

    LaunchedEffect(accountSession?.refreshToken, resumeSignal) {
        val current = accountSession ?: return@LaunchedEffect
        try {
            AppDiagnostics.record("auth", "session_refresh_started")
            val refreshed = withContext(Dispatchers.IO) {
                accountClient.refreshIfNeeded(current)
            }
            if (refreshed !== current && refreshed != current) {
                AppDiagnostics.record("auth", "session_refresh_updated")
                AndroidAccountSessionStore.save(context, refreshed)
                accountSession = refreshed
            }
        } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
            AppDiagnostics.record("auth", "session_refresh_failed", "exception=${error.javaClass.simpleName}")
            showAccountFailure(context.getString(R.string.account_sync_failed), error)
        }
    }

    // Keep the personal media library synchronized even when its screen is not opened.
    // The sync helper serializes this with manual/library-screen sync requests.
    LaunchedEffect(accountSession?.userId, resumeSignal) {
        var session = accountSession ?: return@LaunchedEffect
        try {
            // This effect runs alongside the general session-refresh effect. Refresh
            // independently so a resumed app cannot start library requests with an
            // expired token captured before the other effect finishes.
            val refreshed = withContext(Dispatchers.IO) {
                accountClient.refreshIfNeeded(session)
            }
            if (refreshed != session) {
                session = refreshed
                AndroidAccountSessionStore.save(context, refreshed)
                accountSession = refreshed
            }
            withContext(Dispatchers.IO) {
                syncPersonalMediaLibrary(context, accountClient, session)
            }
            AppDiagnostics.record("library_sync", "background_sync_succeeded")
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            AppDiagnostics.record(
                "library_sync",
                "background_sync_failed",
                "exception=${error.javaClass.simpleName}"
            )
            showAccountFailure(context.getString(R.string.account_sync_failed), error)
        }
    }

    // Sync listening history as independent day buckets. The previous single JSONB
    // row forced large full-document transfers and could time out as history grew.
    LaunchedEffect(accountSession?.userId, resumeSignal) {
        var session = accountSession ?: return@LaunchedEffect
        val syncPrefs = context.getSharedPreferences("rmusence_cloud_sync", Context.MODE_PRIVATE)
        val enabledKey = "enabled:${session.userId}"
        val migrationKey = "history_days_migrated:${session.userId}"

        fun hashHistoryValue(value: String): String =
            MessageDigest.getInstance("SHA-256")
                .digest(value.toByteArray(Charsets.UTF_8))
                .joinToString("") { byte -> "%02x".format(byte) }

        fun extractHistoryDays(historyJson: String?): Map<String, String> {
            if (historyJson.isNullOrBlank()) return emptyMap()
            val days = runCatching {
                org.json.JSONObject(historyJson)
                    .getJSONObject("history")
                    .getJSONObject("days")
            }.getOrNull() ?: return emptyMap()
            val result = linkedMapOf<String, String>()
            val keys = days.keys()
            while (keys.hasNext()) {
                val day = keys.next()
                days.optJSONObject(day)?.let { result[day] = it.toString() }
            }
            return result
        }

        while (true) {
            if (syncPrefs.getBoolean(enabledKey, false)) {
                var ownsHistorySyncLock = false
                try {
                    ownsHistorySyncLock = listeningHistorySyncLock.compareAndSet(false, true)
                    if (!ownsHistorySyncLock) {
                        // A previous cycle may still be finishing a blocking HTTP request.
                        // Let it release the lock instead of running a competing sync.
                        delay(1_000L)
                        continue
                    }
                    session = withContext(Dispatchers.IO) { accountClient.refreshIfNeeded(session) }
                    if (session != accountSession) {
                        AndroidAccountSessionStore.save(context, session)
                        accountSession = session
                    }

                    var localHistory = withContext(Dispatchers.IO) {
                        ListeningStatsStore.exportHistoryJson()
                    }
                    var localDays = extractHistoryDays(localHistory)
                    var remoteVersions = withContext(Dispatchers.IO) {
                        accountClient.loadListeningHistoryDayVersions(session)
                    }

                    // One-time compatibility bridge for accounts created before the
                    // day-bucket table existed. It runs only if both stores are empty.
                    if (remoteVersions.isEmpty() && localDays.isEmpty() &&
                        !syncPrefs.getBoolean(migrationKey, false)
                    ) {
                        val legacyHistory = withContext(Dispatchers.IO) {
                            accountClient.loadListeningHistory(session)
                        }
                        if (!legacyHistory.isNullOrBlank()) {
                            val restored = withContext(Dispatchers.IO) {
                                ListeningStatsStore.importHistoryJson(legacyHistory)
                            }
                            if (!restored) error("Legacy listening history could not be restored.")
                            localHistory = withContext(Dispatchers.IO) {
                                ListeningStatsStore.exportHistoryJson()
                            }
                            localDays = extractHistoryDays(localHistory)
                        }
                        if (legacyHistory.isNullOrBlank() || localDays.isNotEmpty()) {
                            syncPrefs.edit().putBoolean(migrationKey, true).apply()
                        }
                    } else if (remoteVersions.isNotEmpty() || localDays.isNotEmpty()) {
                        syncPrefs.edit().putBoolean(migrationKey, true).apply()
                    }

                    val uploads = linkedMapOf<String, String>()
                    val pulled = mutableSetOf<String>()
                    val pulls = linkedMapOf<String, String>()

                    // Local edits are uploaded as only the changed day JSON objects.
                    for ((day, localDayJson) in localDays) {
                        val localHash = hashHistoryValue(localDayJson)
                        val hashKey = "history_day_hash:${session.userId}:$day"
                        val versionKey = "history_day_updated_at:${session.userId}:$day"
                        val previousHash = syncPrefs.getString(hashKey, "").orEmpty()
                        val remoteVersion = remoteVersions[day]
                        val previousRemoteVersion = syncPrefs.getString(versionKey, "").orEmpty()

                        when {
                            remoteVersion == null -> uploads[day] = localDayJson
                            localHash != previousHash -> uploads[day] = localDayJson
                            remoteVersion != previousRemoteVersion -> pulls[day] = remoteVersion
                            else -> Unit
                        }
                    }

                    // Collect remote-only days first, then download all changed
                    // days in bounded requests instead of issuing one request per day.
                    for ((day, remoteVersion) in remoteVersions) {
                        if (day !in localDays && day !in pulled) pulls.putIfAbsent(day, remoteVersion)
                    }
                    if (pulls.isNotEmpty()) {
                        val remoteDays = withContext(Dispatchers.IO) {
                            accountClient.loadListeningHistoryDays(session, pulls.keys)
                        }
                        remoteDays.forEach { (day, remoteDay) ->
                            val restored = withContext(Dispatchers.IO) {
                                ListeningStatsStore.replaceHistoryDay(day, remoteDay)
                            }
                            if (!restored) error("Cloud history day $day could not be restored.")
                            val remoteVersion = pulls[day] ?: return@forEach
                            syncPrefs.edit()
                                .putString("history_day_hash:${session.userId}:$day", hashHistoryValue(remoteDay))
                                .putString("history_day_updated_at:${session.userId}:$day", remoteVersion)
                                .apply()
                            pulled += day
                        }
                    }

                    if (uploads.isNotEmpty()) {
                        val uploadedAt = withContext(Dispatchers.IO) {
                            accountClient.saveListeningHistoryDays(session, uploads)
                        }
                        val editor = syncPrefs.edit()
                        uploads.forEach { (day, dayJson) ->
                            editor.putString("history_day_hash:${session.userId}:$day", hashHistoryValue(dayJson))
                            editor.putString("history_day_updated_at:${session.userId}:$day", uploadedAt)
                        }
                        editor.putBoolean(migrationKey, true).apply()
                        AppDiagnostics.record(
                            "cloud_sync",
                            "history_days_uploaded",
                            "count=${uploads.size}"
                        )
                    }
                    if (pulled.isNotEmpty()) {
                        AppDiagnostics.record(
                            "cloud_sync",
                            "history_days_restored",
                            "count=${pulled.size}"
                        )
                    }
                    cloudSyncFailureNotifiedForUser = ""
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    AppDiagnostics.record(
                        "cloud_sync",
                        "sync_cycle_failed",
                        "exception=${error.javaClass.simpleName}"
                    )
                    if (cloudSyncFailureNotifiedForUser != session.userId) {
                        showAccountFailure(context.getString(R.string.account_sync_failed), error)
                        cloudSyncFailureNotifiedForUser = session.userId
                    }
                } finally {
                    if (ownsHistorySyncLock) listeningHistorySyncLock.set(false)
                }
            }
            delay(60_000L)
        }
    }

    // Stable local identifier retained for profile metadata.
    val localDeviceId = remember(prefs) {
        prefs.getString("localDeviceId", null)
            ?: prefs.getString("localDeviceId", null)
            ?: UUID.randomUUID().toString().also {
                prefs.edit().putString("localDeviceId", it).apply()
            }
    }
    val installRegistrationId = remember(prefs) {
        prefs.getString("installRegistrationId", null) ?: localDeviceId.also {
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

    var settingsSyncReadyUser by remember { mutableStateOf("") }
    var applyingCloudSettings by remember { mutableStateOf(false) }
    var settingsSyncStatus by remember { mutableStateOf("") }
    var lastAppliedCloudSettingsJson by remember { mutableStateOf("") }

    fun portableSettingsJson(): String = org.json.JSONObject()
        .put("schemaVersion", 2)
        .put("theme", selectedTheme)
        .put("lightAccent", lightAccent)
        .put("darkAccent", darkAccent)
        .put("gradientStart", gradientStartColor)
        .put("gradientMiddle", gradientMiddleColor)
        .put("gradientEnd", gradientEndColor)
        .put("language", selectedLanguage)
        .put("discordPresenceEnabled", discordPresenceEnabled)
        .put("autoTrackDraft", autoTrackDraft)
        .put("collectStatistics", collectStatistics)
        .put("appName", appName)
        .put("details", details)
        .put("state", state)
        .put("largeImage", largeImage)
        .put("smallImage", smallImage)
        .put("activeProfile", activeProfile)
        .put("profiles", org.json.JSONArray().apply {
            profileNames.sorted().forEach { name ->
                val raw = prefs.getString("profile:" + name, null) ?: return@forEach
                val portableProfile = runCatching { org.json.JSONObject(raw) }.getOrNull()
                    ?: return@forEach
                // Device identity is local metadata and must not travel with account settings.
                portableProfile.remove("modifiedByDeviceId")
                put(org.json.JSONObject().put("name", name).put("data", portableProfile))
            }
        })
        .toString()

    fun applyPortableSettings(json: String) {
        val remote = org.json.JSONObject(json)
        applyingCloudSettings = true
        try {
            selectedTheme = remote.optString("theme", selectedTheme)
                .takeIf { it in setOf("system", "light", "dark", "cosmic") } ?: selectedTheme
            val remoteLightAccent = remote.optLong("lightAccent", lightAccent)
            val remoteDarkAccent = remote.optLong("darkAccent", darkAccent)
            lightAccent = when {
                remoteLightAccent == 0xFFFFFFFFL -> 0xFF7135C8L
                remoteLightAccent in 0xFF000000L..0xFFFFFFFFL -> remoteLightAccent
                else -> lightAccent
            }
            darkAccent = when {
                remoteDarkAccent == 0xFFB38AFFL || remoteDarkAccent == 0xFF000000L -> 0xFF9A35FFL
                remoteDarkAccent in 0xFF000000L..0xFFFFFFFFL -> remoteDarkAccent
                else -> darkAccent
            }
            lightAccentInput = themeColorHex(lightAccent)
            darkAccentInput = themeColorHex(darkAccent)
            gradientStartColor = remote.optLong("gradientStart", gradientStartColor)
                .takeIf { it in 0x00000000L..0xFFFFFFFFL && (it ushr 24) > 0L } ?: gradientStartColor
            gradientMiddleColor = remote.optLong("gradientMiddle", gradientMiddleColor)
                .takeIf { it in 0x00000000L..0xFFFFFFFFL && (it ushr 24) > 0L } ?: gradientMiddleColor
            gradientEndColor = remote.optLong("gradientEnd", gradientEndColor)
                .takeIf { it in 0x00000000L..0xFFFFFFFFL && (it ushr 24) > 0L } ?: gradientEndColor
            gradientStartInput = themeColorHex(gradientStartColor)
            gradientMiddleInput = themeColorHex(gradientMiddleColor)
            gradientEndInput = themeColorHex(gradientEndColor)
            themePrefs.edit()
                .putString("theme", selectedTheme)
                .putLong("lightAccent", lightAccent)
                .putLong("darkAccent", darkAccent)
                .putLong("gradient_start", gradientStartColor)
                .putLong("gradient_middle", gradientMiddleColor)
                .putLong("gradient_end", gradientEndColor)
                .apply()
            selectedLanguage = remote.optString("language", selectedLanguage)
                .takeIf { it in setOf("system", "en", "ru", "de", "fr", "it") } ?: selectedLanguage
            val languageTags = if (selectedLanguage == "system") "" else selectedLanguage
            if (localeManager.applicationLocales.toLanguageTags() != languageTags) {
                localeManager.applicationLocales = android.os.LocaleList.forLanguageTags(languageTags)
            }
            discordPresenceEnabled = remote.optBoolean("discordPresenceEnabled", discordPresenceEnabled)
            prefs.edit().putBoolean("discordPresenceEnabled", discordPresenceEnabled).apply()
            DiscordPresenceRuntime.setEnabled(discordPresenceEnabled, prefs)
            autoTrackDraft = remote.optBoolean("autoTrackDraft", autoTrackDraft)
            prefs.edit().putBoolean("autoTrackDraft", autoTrackDraft).apply()
            collectStatistics = remote.optBoolean("collectStatistics", collectStatistics)
            prefs.edit().putBoolean("collect_statistics", collectStatistics).apply()
            appName = remote.optString("appName", appName)
            details = remote.optString("details", details)
            state = remote.optString("state", state)
            largeImage = remote.optString("largeImage", largeImage)
            smallImage = remote.optString("smallImage", smallImage)
            activeProfile = remote.optString("activeProfile", activeProfile)
            val remoteProfiles = remote.optJSONArray("profiles")
            if (remoteProfiles != null) {
                val editor = prefs.edit()
                prefs.all.keys.filter { it.startsWith("profile:") }.forEach(editor::remove)
                val restoredNames = mutableListOf<String>()
                for (index in 0 until remoteProfiles.length()) {
                    val entry = remoteProfiles.optJSONObject(index) ?: continue
                    val name = entry.optString("name").trim()
                    val data = entry.optJSONObject("data") ?: continue
                    if (name.isBlank()) continue
                    // Rebind profile ownership metadata to this installation after cloud restore.
                    data.put("modifiedByDeviceId", localDeviceId)
                    editor.putString("profile:" + name, data.toString())
                    restoredNames += name
                }
                profileNames = restoredNames.distinct().sorted()
                editor.putStringSet("profiles", profileNames.toSet())
                editor.apply()
            }
            prefs.edit()
                .putString("appName", appName)
                .putString("details", details)
                .putString("state", state)
                .putString("largeImage", largeImage)
                .putString("smallImage", smallImage)
                .putString("activeProfile", activeProfile)
                .apply()
            lastAppliedCloudSettingsJson = portableSettingsJson()
        } finally {
            applyingCloudSettings = false
        }
    }

    // First sign-in: restore an existing cloud snapshot; if none exists, seed it
    // from this device without touching local-only permissions or the app allowlist.
    LaunchedEffect(accountSession?.userId, resumeSignal) {
        val initialSession = accountSession ?: run {
            settingsSyncReadyUser = ""
            return@LaunchedEffect
        }
        try {
            var session = withContext(Dispatchers.IO) {
                accountClient.refreshIfNeeded(initialSession)
            }
            if (session != initialSession) {
                AndroidAccountSessionStore.save(context, session)
                accountSession = session
            }
            val remote = withContext(Dispatchers.IO) { accountClient.loadUserSettings(session) }
            if (remote == null) {
                try {
                    val seeded = withContext(Dispatchers.IO) {
                        accountClient.saveUserSettings(session, portableSettingsJson())
                    }
                    prefs.edit().putString("settings_sync_updated_at:${session.userId}", seeded.updatedAt).apply()
                    lastAppliedCloudSettingsJson = portableSettingsJson()
                } catch (_: UserSettingsConflictException) {
                    // A second device seeded first. Adopt that canonical initial snapshot.
                    val seededElsewhere = withContext(Dispatchers.IO) { accountClient.loadUserSettings(session) }
                        ?: throw IllegalStateException("Initial settings snapshot could not be loaded.")
                    applyPortableSettings(seededElsewhere.settingsJson)
                    prefs.edit().putString("settings_sync_updated_at:${session.userId}", seededElsewhere.updatedAt).apply()
                }
            } else {
                applyPortableSettings(remote.settingsJson)
                prefs.edit().putString("settings_sync_updated_at:${session.userId}", remote.updatedAt).apply()
            }
            settingsSyncReadyUser = session.userId
            settingsSyncStatus = "Synced"
            // Poll while signed in so changes made on another paired account device arrive here.
            while (accountSession?.userId == session.userId) {
                delay(45_000L)
                session = withContext(Dispatchers.IO) { accountClient.refreshIfNeeded(session) }
                if (session != accountSession) {
                    AndroidAccountSessionStore.save(context, session)
                    accountSession = session
                }
                val latest = withContext(Dispatchers.IO) { accountClient.loadUserSettings(session) } ?: continue
                val known = prefs.getString("settings_sync_updated_at:${session.userId}", "").orEmpty()
                if (latest.updatedAt.isNotBlank() && latest.updatedAt != known) {
                    applyPortableSettings(latest.settingsJson)
                    prefs.edit().putString("settings_sync_updated_at:${session.userId}", latest.updatedAt).apply()
                    settingsSyncStatus = "Synced"
                }
            }
        } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
            settingsSyncStatus = "Sync unavailable"
            showAccountFailure(context.getString(R.string.account_sync_failed), error)
            AppDiagnostics.record("settings_sync", "sync_failed", "exception=${error.javaClass.simpleName}")
        }
    }

    // Push preference changes shortly after the user changes them. The allowlist
    // and Android runtime grants are intentionally absent from this payload.
    LaunchedEffect(
        accountSession?.userId, settingsSyncReadyUser, selectedTheme, lightAccent, darkAccent,
        gradientStartColor, gradientMiddleColor, gradientEndColor, selectedLanguage,
        discordPresenceEnabled, autoTrackDraft, collectStatistics,
        appName, details, state, largeImage, smallImage, activeProfile, profileNames
    ) {
        val session = accountSession ?: return@LaunchedEffect
        if (settingsSyncReadyUser != session.userId || applyingCloudSettings) return@LaunchedEffect
        delay(700L)
        val settingsJson = portableSettingsJson()
        if (settingsJson == lastAppliedCloudSettingsJson) return@LaunchedEffect
        try {
            val current = withContext(Dispatchers.IO) { accountClient.refreshIfNeeded(session) }
            if (current != session) {
                AndroidAccountSessionStore.save(context, current)
                accountSession = current
            }
            val knownUpdatedAt = prefs.getString("settings_sync_updated_at:${current.userId}", "").orEmpty()
            val savedSettings = withContext(Dispatchers.IO) {
                accountClient.saveUserSettings(current, settingsJson, knownUpdatedAt.takeIf { it.isNotBlank() })
            }
            prefs.edit().putString("settings_sync_updated_at:${current.userId}", savedSettings.updatedAt).apply()
            lastAppliedCloudSettingsJson = settingsJson
            settingsSyncStatus = "Synced"
        } catch (_: UserSettingsConflictException) {
            // Another device committed first. Adopt its newer snapshot instead of retrying stale data.
            val conflictSession = accountSession ?: session
            val latest = withContext(Dispatchers.IO) { accountClient.loadUserSettings(conflictSession) }
            if (latest != null) {
                applyPortableSettings(latest.settingsJson)
                prefs.edit().putString("settings_sync_updated_at:${conflictSession.userId}", latest.updatedAt).apply()
                settingsSyncStatus = "Synced"
            } else {
                settingsSyncStatus = "Sync pending"
            }
        } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
            settingsSyncStatus = "Sync pending"
            showAccountFailure(context.getString(R.string.account_sync_failed), error)
            AppDiagnostics.record("settings_sync", "push_failed", "exception=${error.javaClass.simpleName}")
        }
    }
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
                        .put("modifiedByDeviceId", localDeviceId)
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

    LaunchedEffect(installRegistrationId, statsRefreshKey, legalConsentAccepted) {
        if (!legalConsentAccepted) {
            installCountLoading = false
            uniqueDeviceCountLoading = false
            statsRefreshing = false
            manualStatsRefreshRequested = false
            return@LaunchedEffect
        }
        statsRefreshing = manualStatsRefreshRequested
        installCountLoading = true
        uniqueDeviceCountLoading = true
        try {
            val results = withTimeoutOrNull(8_000L) {
                withContext(Dispatchers.IO) {
                    val installs = runCatching { InstallCounter.registerAndGet(installRegistrationId) }.getOrNull()
                    val devices = runCatching { accountClient.globalUserCount() }.getOrNull()
                    installs to devices
                }
            }
            results?.let {
                installCount = it.first
                uniqueDeviceCount = it.second
            }
        } finally {
            installCountLoading = false
            uniqueDeviceCountLoading = false
            statsRefreshing = false
            manualStatsRefreshRequested = false
        }
    }

    LaunchedEffect(track?.title, track?.artist, track?.isPlaying, autoTrackDraft) {
        if (autoTrackDraft && track?.isPlaying == true) {
            details = track?.title?.takeIf { it.isNotBlank() } ?: details
            state = track?.artist?.takeIf { it.isNotBlank() } ?: state
        }
    }

    LaunchedEffect(
        activity,
        legalConsentAccepted,
        discordPresenceEnabled,
        track?.title,
        track?.artist,
        track?.isPlaying,
        track?.durationMs
    ) {
        if (!legalConsentAccepted) return@LaunchedEffect
        if (activity == null || !DiscordPresenceRuntime.initialize(activity, prefs)) {
            if (discordPresenceEnabled) {
                discordPresenceStatus = context.getString(R.string.discord_presence_unavailable)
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

    if (!legalConsentAccepted) {
        RMusenceDialog(
            onDismissRequest = { },
            title = { Text(stringResource(R.string.legal_welcome_title), color = Foreground, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(stringResource(R.string.legal_welcome_message), color = Muted, fontSize = 13.sp, lineHeight = 19.sp)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = acceptPrivacyPolicy, onCheckedChange = { acceptPrivacyPolicy = it })
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.legal_accept_prefix), color = Foreground, fontSize = 12.sp)
                            TextButton(onClick = { openLegalDocument(PRIVACY_POLICY_URL) }, contentPadding = PaddingValues(0.dp)) { Text(stringResource(R.string.privacy_policy_link), color = MaterialTheme.colorScheme.primary) }
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = acceptTermsOfUse, onCheckedChange = { acceptTermsOfUse = it })
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.legal_accept_prefix), color = Foreground, fontSize = 12.sp)
                            TextButton(onClick = { openLegalDocument(TERMS_OF_USE_URL) }, contentPadding = PaddingValues(0.dp)) { Text(stringResource(R.string.terms_of_use_link), color = MaterialTheme.colorScheme.primary) }
                        }
                    }
                }
            },
            confirmButton = {
                Button(enabled = acceptPrivacyPolicy && acceptTermsOfUse, onClick = {
                    prefs.edit().putString("legal_consent_version", LEGAL_DOCUMENT_VERSION).putString("google_login_prompt_version", GOOGLE_LOGIN_PROMPT_VERSION).apply()
                    showBackgroundDialog = false
                    showGoogleLoginPrompt = accountSession == null
                    legalConsentAccepted = true
                }, colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary, disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                    Text(stringResource(R.string.legal_accept_continue), color = MaterialTheme.colorScheme.onPrimary)
                }
            },
        )
    }

    if (showGoogleLoginPrompt && legalConsentAccepted && accountSession == null) {
        RMusenceDialog(
            onDismissRequest = {
                showGoogleLoginPrompt = false
                showBackgroundDialog = !prefs.getBoolean("background_permission_prompt_shown", false)
            },
            title = { Text(stringResource(R.string.google_login_prompt_title), color = Foreground, fontWeight = FontWeight.Bold) },
            text = { Text(stringResource(R.string.google_login_prompt_message), color = Muted, fontSize = 13.sp, lineHeight = 19.sp) },
            confirmButton = {
                Button(
                    onClick = {
                        showGoogleLoginPrompt = false
                        runCatching {
                            val request = accountClient.createGoogleOAuthRequest(SupabaseAccountClient.REDIRECT_URI)
                            context.getSharedPreferences("rmusence_oauth", Context.MODE_PRIVATE)
                                .edit().putString("pkce_verifier", request.verifier).apply()
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(request.url)))
                        }.onFailure { showAccountNotice(context.getString(R.string.account_sign_in_failed)) }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                ) { Text(stringResource(R.string.google_login_prompt_sign_in), color = MaterialTheme.colorScheme.onPrimary) }
            },
            dismissButton = {
                TextButton(onClick = {
                    showGoogleLoginPrompt = false
                    showBackgroundDialog = !prefs.getBoolean("background_permission_prompt_shown", false)
                }) {
                    Text(stringResource(R.string.google_login_prompt_later), color = Muted)
                }
            },
        )
    }

    if (showBackgroundDialog) {
        RMusenceDialog(
            onDismissRequest = {
                showBackgroundDialog = false
                prefs.edit().putBoolean("background_permission_prompt_shown", true).apply()
            },
            title = { Text(stringResource(R.string.background_activity_title), color = Foreground) },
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
                }) { Text(stringResource(R.string.background_activity_open), color = MaterialTheme.colorScheme.primary) }
            },
            dismissButton = {
                TextButton(onClick = {
                    showBackgroundDialog = false
                    prefs.edit().putBoolean("background_permission_prompt_shown", true).apply()
                }) { Text(stringResource(R.string.later), color = Muted) }
            },
        )
    }

    if (showMusicAccessDialog && !listenerAccess) {
        RMusenceDialog(
            onDismissRequest = {
                showMusicAccessDialog = false
                musicAccessPromptDismissedThisSession = true
            },
            title = { Text(stringResource(R.string.music_access_title), color = Foreground, fontWeight = FontWeight.Bold) },
            text = { Text(stringResource(R.string.music_access_description), color = Muted, fontSize = 13.sp, lineHeight = 19.sp) },
            confirmButton = {
                Button(
                    onClick = {
                        showMusicAccessDialog = false
                        musicAccessPromptDismissedThisSession = true
                        onOpenNotificationSettings()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                ) { Text(stringResource(R.string.grant_access), color = MaterialTheme.colorScheme.onPrimary) }
            },
            dismissButton = {
                TextButton(onClick = {
                    showMusicAccessDialog = false
                    musicAccessPromptDismissedThisSession = true
                }) { Text(stringResource(R.string.later), color = Muted) }
            },
        )
    }

    Surface(Modifier.fillMaxSize(), color = Night) {
        Box(Modifier.fillMaxSize().background(
            Brush.linearGradient(
                colors = when (effectiveTheme) {
                    "light" -> listOf(Color(0xFFF7F7F8), Color(0xFFF7F7F8))
                    "dark" -> listOf(Color(0xFF111113), Color(0xFF111113))
                    else -> listOf(
                        LocalCosmicGradient.current[0].copy(alpha = .34f),
                        Night,
                        LocalCosmicGradient.current[1].copy(alpha = .28f),
                        LocalCosmicGradient.current[2].copy(alpha = .22f)
                    )
                },
                start = Offset.Zero, end = Offset(1100f, 1800f)
            )
        )) {
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = if (largeFontScale) 10.dp else 16.dp, vertical = if (largeFontScale) 6.dp else 9.dp)) {
                // Persistent Quello-inspired glass header.
                val menuOpenDescription = stringResource(R.string.menu_open)
                Row(
                    Modifier.fillMaxWidth()
                        .background(surfaceGradient(listOf(Color(0xFF35105F), Color(0xFF21102F), Color(0xFF5A103E))), RoundedCornerShape(24.dp))
                        .border(1.dp, standardThemeOutline(), RoundedCornerShape(24.dp))
                         .padding(horizontal = if (largeFontScale) 8.dp else 11.dp, vertical = if (largeFontScale) 8.dp else 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box {
                        Box(Modifier.size(39.dp).clip(CircleShape)
                            .background(if (LocalAppearance.current == "cosmic") Color(0xFF32144F) else Glass)
                            .clickable { menuExpanded = !menuExpanded }
                            .semantics { contentDescription = menuOpenDescription },
                            contentAlignment = Alignment.Center) {
                            Text("☰", color = Foreground, fontSize = 21.sp)
                        }
                        DropdownMenu(
                            expanded = menuExpanded,
                            onDismissRequest = { menuExpanded = false },
                            modifier = Modifier
                                .width(232.dp)
                                .background(
                                    Brush.linearGradient(
                                        colors = if (LocalAppearance.current == "cosmic") listOf(Color(0xF51D102D), Color(0xF5120B20), Color(0xF5260D2A)) else listOf(Glass, Deep, Glass),
                                        start = Offset.Zero,
                                        end = Offset(420f, 900f)
                                    ),
                                    RoundedCornerShape(22.dp)
                                )
                                .border(
                                    1.dp,
                                    standardThemeOutline(),
                                    RoundedCornerShape(22.dp)
                                ),
                            shape = RoundedCornerShape(22.dp),
                            containerColor = Color.Transparent,
                            tonalElevation = 0.dp,
                            shadowElevation = 18.dp
                        ) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.account_title), color = Foreground) },
                                onClick = { navigateToPage("account"); menuExpanded = false },
                                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp)
                            )
                            DropdownMenuItem(text = { Text(stringResource(R.string.connect_with_us), color = Foreground) }, onClick = { menuExpanded = false; navigateToPage("contact") }, contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp))
                            DropdownMenuItem(text = { Text(stringResource(R.string.menu_privacy_policy), color = Foreground) }, onClick = { menuExpanded = false; openLegalDocument(PRIVACY_POLICY_URL) }, contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp))
                            DropdownMenuItem(text = { Text(stringResource(R.string.menu_terms_of_use), color = Foreground) }, onClick = { menuExpanded = false; openLegalDocument(TERMS_OF_USE_URL) }, contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp))
                            DropdownMenuItem(text = { Text(stringResource(R.string.menu_license_copyright), color = Foreground) }, onClick = { menuExpanded = false; openLegalDocument(LICENSE_URL) }, contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp))
                        }
                    }
                    Spacer(Modifier.width(6.dp))
                    val settingsLabel = stringResource(R.string.settings_tab)
                    Box(
                        Modifier.size(39.dp).clip(CircleShape)
                            .background(if (page == "settings") MaterialTheme.colorScheme.primaryContainer else if (LocalAppearance.current == "cosmic") Color(0xFF32144F) else Glass)
                            .semantics { contentDescription = settingsLabel }
                            .clickable { navigateToPage("settings"); menuExpanded = false },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("⚙", color = if (page == "settings") MaterialTheme.colorScheme.onPrimaryContainer else Foreground, fontSize = 23.sp)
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
                        Text(appBrandName, color = Foreground, fontSize = 19.sp, fontWeight = FontWeight.Bold, maxLines = if (largeFontScale) 2 else 1)
                        if (!largeFontScale) Text(stringResource(R.string.app_tagline), color = Muted, fontSize = 9.sp)
                    }
                    if (!largeFontScale) {
                        Box(Modifier.background(diagonal(listOf(Violet.copy(alpha = .35f), Magenta.copy(alpha = .25f), Red.copy(alpha = .25f))), CircleShape)
                            .border(1.dp, Magenta.copy(alpha = .55f), CircleShape).padding(horizontal = 11.dp, vertical = 8.dp)) {
                            Text(stringResource(R.string.app_badge_beta), color = Foreground, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                        }
                    }
                    Spacer(Modifier.width(if (largeFontScale) 4.dp else 8.dp))
                    if (accountSession == null) {
                        Box(
                            Modifier.clip(RoundedCornerShape(13.dp))
                                .background(diagonal(listOf(Violet, Magenta, Red)))
                                .border(1.dp, Color.White.copy(alpha = .28f), RoundedCornerShape(13.dp))
                                .clickable {
                                    runCatching {
                                        val request = accountClient.createGoogleOAuthRequest(SupabaseAccountClient.REDIRECT_URI)
                                        context.getSharedPreferences("rmusence_oauth", Context.MODE_PRIVATE)
                                            .edit().putString("pkce_verifier", request.verifier).apply()
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(request.url)))
                                    }.onFailure { showAccountNotice(context.getString(R.string.google_sign_in_start_failed)) }
                                }
                                 .padding(horizontal = if (largeFontScale) 10.dp else 13.dp, vertical = 9.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(if (largeFontScale) "G" else stringResource(R.string.top_login), color = Foreground, fontSize = if (largeFontScale) 16.sp else 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                    } else {
                        Box {
                            Box(
                                Modifier.size(38.dp).clip(CircleShape)
                                    .background(diagonal(listOf(Violet, Magenta, Red)))
                                    .border(1.5.dp, Color.White.copy(alpha = .8f), CircleShape)
                                    .clickable { accountMenuExpanded = !accountMenuExpanded },
                                contentAlignment = Alignment.Center
                            ) {
                                val avatar = googleAvatar
                                if (avatar != null) {
                                    Image(
                                        bitmap = avatar.asImageBitmap(),
                                        contentDescription = stringResource(R.string.account_google_title),
                                        modifier = Modifier.fillMaxSize().clip(CircleShape),
                                        contentScale = ContentScale.Crop
                                    )
                                } else {
                                    Text(
                                        accountSession?.email?.firstOrNull()?.uppercase() ?: "G",
                                        color = Foreground,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                            DropdownMenu(
                                expanded = accountMenuExpanded,
                                onDismissRequest = { accountMenuExpanded = false },
                                modifier = Modifier.width(210.dp)
                                    .background(surfaceGradient(listOf(Glass, Deep, Glass)), RoundedCornerShape(18.dp))
                                    .border(1.dp, standardThemeOutline(), RoundedCornerShape(18.dp))
                                    .clip(RoundedCornerShape(18.dp)),
                                shape = RoundedCornerShape(18.dp),
                                containerColor = Color.Transparent,
                                tonalElevation = 0.dp,
                                shadowElevation = 18.dp
                            ) {
                                DropdownMenuItem(
                                    text = { Text(accountSession?.email ?: stringResource(R.string.account_google_title), color = Muted, fontSize = 11.sp) },
                                    onClick = { accountMenuExpanded = false },
                                    enabled = false
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.top_logout), color = Foreground, fontWeight = FontWeight.SemiBold) },
                                    onClick = {
                                        AndroidAccountSessionStore.clear(context)
                                        accountSession = null
                                        googleAvatar = null
                                        accountMenuExpanded = false
                                        showAccountNotice(context.getString(R.string.account_signed_out))
                                    },
                                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 9.dp)
                                )
                            }
                        }
                    }
                }

                AnimatedVisibility(
                    visible = topNotice.isNotBlank(),
                    enter = fadeIn(tween(210, easing = androidx.compose.animation.core.FastOutSlowInEasing)) +
                        slideInVertically(tween(250, easing = androidx.compose.animation.core.FastOutSlowInEasing)) { -it / 3 },
                    exit = fadeOut(tween(150, easing = androidx.compose.animation.core.FastOutSlowInEasing)) +
                        slideOutVertically(tween(190, easing = androidx.compose.animation.core.FastOutSlowInEasing)) { -it / 4 }
                ) {
                    Column {
                        Text(
                            topNotice,
                            modifier = Modifier.fillMaxWidth()
                                .background(surfaceGradient(listOf(Glass, Deep, Glass)), RoundedCornerShape(16.dp))
                                .border(1.dp, standardThemeOutline(), RoundedCornerShape(16.dp))
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            color = Foreground,
                            fontSize = 11.sp,
                            lineHeight = 16.sp
                        )
                        Spacer(Modifier.height(8.dp))
                    }
                }
                Spacer(Modifier.height(15.dp))
                PullToRefreshBox(
                    isRefreshing = statsRefreshing,
                    onRefresh = {
                        if (!statsRefreshing) {
                            manualStatsRefreshRequested = true
                            statsRefreshKey++
                        }
                    },
                    modifier = Modifier.weight(1f).fillMaxWidth()
                ) {
                    Column(
                        Modifier.fillMaxSize().then(
                            if (page == "player") Modifier else Modifier.verticalScroll(rememberScrollState())
                        ),
                        verticalArrangement = if (page == "player") Arrangement.Top else Arrangement.spacedBy(15.dp)
                    ) {
                    // Key each destination so outgoing settings/statistics content is disposed
                    // before a new page is composed after appearance or density changes.
                    androidx.compose.runtime.key(page, effectiveTheme, selectedFontId, fontSizePercent) {
                        Column(
                            if (page == "player") Modifier.fillMaxSize() else Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(15.dp)
                        ) {
                        CompositionLocalProvider(LocalCurrentPage provides page) {
when (page) {
                        "library" -> {
                            PageHeading(stringResource(R.string.library_title), stringResource(R.string.library_subtitle))
                            PersonalMediaLibraryScreen(
                                accountSession = accountSession,
                                accountClient = accountClient,
                                onMessage = { message ->
                                    if (message == context.getString(R.string.library_imported_local) || message == context.getString(R.string.library_sign_in_required)) accountMessage = message
                                    else showAccountNotice(message)
                                },
                                onPlay = { selected ->
                                    runCatching {
                                        if (libraryPlayback.play(selected)) {
                                            navigateToPage("player")
                                        } else {
                                            accountMessage = context.getString(R.string.playback_audio_focus_unavailable)
                                        }
                                    }.onFailure {
                                        accountMessage = it.message ?: context.getString(R.string.library_operation_failed)
                                    }
                                },
                                onSearch = { navigateToPage("music_search") }
                            )
                        }
                        "music_search" -> {
                            PageHeading(stringResource(R.string.music_search_title), stringResource(R.string.library_title))
                            TextButton(onClick = { navigateBack() }) {
                                Text("‹  " + stringResource(R.string.library_title), color = AccentText)
                            }
                            OnlineMusicSearchScreen(
                                onAdded = { message -> showAccountNotice(message) },
                                onPlay = { selected ->
                                    runCatching {
                                        if (libraryPlayback.play(selected)) {
                                            navigateBack()
                                            navigateToPage("player")
                                        } else {
                                            accountMessage = context.getString(R.string.playback_audio_focus_unavailable)
                                        }
                                    }.onFailure {
                                        accountMessage = it.message ?: context.getString(R.string.library_operation_failed)
                                    }
                                }
                            )
                        }
                        "player" -> {
                            PersonalLibraryFullPlayerScreen(
                                modifier = Modifier.fillMaxSize(),
                                state = libraryPlaybackState,
                                onToggle = { libraryPlayback.toggle() },
                                onSeek = { libraryPlayback.seekTo(it) },
                                onCollapse = { navigateBack() },
                                onStop = {
                                    // Navigation is driven by the playback state observer above.
                                    libraryPlayback.stop()
                                },
                                onDelete = {
                                    libraryPlaybackState?.let { playback ->
                                        PersonalMediaLibraryStore.remove(context, playback.track)
                                        libraryPlayback.stop()
                                    }
                                }
                            )
                        }
                        "settings" -> {
                            val syncStatusLabel = when (settingsSyncStatus) {
                                "Synced" -> R.string.sync_status_synced
                                "Sync unavailable" -> R.string.sync_status_unavailable
                                "Sync pending" -> R.string.sync_status_pending
                                else -> R.string.sync_status_not_synced
                            }
                            PageHeading(stringResource(R.string.settings_title), appBrandName)
                            Text(
                                stringResource(R.string.settings_sync_status, stringResource(syncStatusLabel)),
                                color = Muted, fontSize = 11.sp
                            )
                            Panel(stringResource(R.string.settings_title), accent = true, stableKey = "panel_settings_title") {
                                GradientButton(stringResource(R.string.settings_section_personalization)) { navigateToPage("settings_personalization") }
                                GradientButton(stringResource(R.string.settings_section_presence)) { navigateToPage("settings_presence") }
                                GradientButton(stringResource(R.string.settings_section_statistics)) { navigateToPage("settings_statistics") }
                                GradientButton(stringResource(R.string.settings_section_apps)) { navigateToPage("settings_apps") }
                                GradientButton(stringResource(R.string.settings_section_account)) { navigateToPage("settings_account") }
                                GradientButton(stringResource(R.string.settings_section_about)) { navigateToPage("settings_about") }
                            }
                        }
                        "settings_personalization" -> {
                            PageHeading(stringResource(R.string.settings_section_personalization), stringResource(R.string.settings_title))
                            TextButton(onClick = { navigateBack() }) { Text("‹  " + stringResource(R.string.settings_title), color = AccentText) }
                                                        Panel(stringResource(R.string.language_setting_title), stableKey = "panel_language_setting_title") {
                                                            val languageChoices = listOf(
                                                                "system" to stringResource(R.string.language_system),
                                                                "en" to stringResource(R.string.language_english),
                                                                "ru" to stringResource(R.string.language_russian),
                                                                "de" to stringResource(R.string.language_german),
                                                                "fr" to stringResource(R.string.language_french),
                                                                "it" to stringResource(R.string.language_italian)
                                                            )
                                                            var languageMenuExpanded by remember { mutableStateOf(false) }
                                                            Column {
                                                                Row(
                                                                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                                                                        .background(Glass).clickable { languageMenuExpanded = !languageMenuExpanded }
                                                                        .padding(horizontal = 12.dp, vertical = 11.dp),
                                                                    verticalAlignment = Alignment.CenterVertically,
                                                                    horizontalArrangement = Arrangement.SpaceBetween
                                                                ) {
                                                                    Text(languageChoices.firstOrNull { it.first == selectedLanguage }?.second ?: stringResource(R.string.language_system), color = Foreground, modifier = Modifier.weight(1f))
                                                                    Text("⌄", color = AccentText)
                                                                }
                                                                AnimatedVisibility(visible = languageMenuExpanded, enter = fadeIn(tween(240, easing = androidx.compose.animation.core.FastOutSlowInEasing)) + expandVertically(tween(300, easing = androidx.compose.animation.core.FastOutSlowInEasing)), exit = fadeOut(tween(180, easing = androidx.compose.animation.core.FastOutSlowInEasing)) + shrinkVertically(tween(260, easing = androidx.compose.animation.core.FastOutSlowInEasing))) {
                                                                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Glass).border(1.dp, standardThemeOutline(), RoundedCornerShape(16.dp)).padding(6.dp)) {
                                                                        languageChoices.forEach { (tag, label) ->
                                                                            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(11.dp)).clickable {
                                                                                selectedLanguage = tag
                                                                                val tags = if (tag == "system") "" else tag
                                                                                localeManager.applicationLocales = android.os.LocaleList.forLanguageTags(tags)
                                                                                languageMenuExpanded = false
                                                                            }.padding(horizontal = 12.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                                                                                Text(label, color = Foreground, modifier = Modifier.weight(1f))
                                                                                if (tag == selectedLanguage) Text("✓", color = AccentText)
                                                                            }
                                                                        }
                                                                    }
                                                                }
                                                            }
                                                        }
                                                        Panel(stringResource(R.string.settings_appearance), stableKey = "panel_settings_appearance") {
                                                            val themes = listOf(
                                                                "system" to stringResource(R.string.theme_system),
                                                                "light" to stringResource(R.string.theme_light),
                                                                "dark" to stringResource(R.string.theme_dark),
                                                                "cosmic" to "R.MusEnce"
                                                            )
                                                            var themeMenuExpanded by remember { mutableStateOf(false) }
                                                            Column {
                                                                Row(
                                                                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                                                                        .background(Glass).clickable { themeMenuExpanded = !themeMenuExpanded }
                                                                        .padding(horizontal = 12.dp, vertical = 11.dp),
                                                                    verticalAlignment = Alignment.CenterVertically,
                                                                    horizontalArrangement = Arrangement.SpaceBetween
                                                                ) {
                                                                    Text(themes.firstOrNull { it.first == selectedTheme }?.second ?: stringResource(R.string.theme_system), color = Foreground, modifier = Modifier.weight(1f))
                                                                    Text("⌄", color = AccentText)
                                                                }
                                                                AnimatedVisibility(visible = themeMenuExpanded, enter = fadeIn(tween(240, easing = androidx.compose.animation.core.FastOutSlowInEasing)) + expandVertically(tween(300, easing = androidx.compose.animation.core.FastOutSlowInEasing)), exit = fadeOut(tween(180, easing = androidx.compose.animation.core.FastOutSlowInEasing)) + shrinkVertically(tween(260, easing = androidx.compose.animation.core.FastOutSlowInEasing))) {
                                                                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Glass).border(1.dp, standardThemeOutline(), RoundedCornerShape(16.dp)).padding(6.dp)) {
                                                                        themes.forEach { (key, label) ->
                                                                            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(11.dp)).clickable {
                                                                                selectedTheme = key
                                                                                themePrefs.edit().putString("theme", key).apply()
                                                                                themeMenuExpanded = false
                                                                            }.padding(horizontal = 12.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                                                                                Text(label, color = Foreground, modifier = Modifier.weight(1f))
                                                                                if (key == selectedTheme) Text("✓", color = AccentText)
                                                                            }
                                                                        }
                                                                    }
                                                                }
                                                            }
                                                            if (selectedTheme == "light" || selectedTheme == "dark") {
                                                                Spacer(Modifier.height(12.dp))
                                                                Text(androidx.compose.ui.res.stringResource(ru.rbarty.ymusence.R.string.ui_accent_color), color = Foreground, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                                                val selectedAccent = if (selectedTheme == "light") lightAccent else darkAccent
                                                                Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                                                                    accentPalette.filter { (effectiveTheme != "light" || it != 0xFFFFFFFFL) && (effectiveTheme != "dark" || it != 0xFF000000L) }.chunked(4).forEach { rowColors ->
                                                                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                                                            rowColors.forEach { colorValue ->
                                                                                Box(
                                                                                    Modifier.size(34.dp).clip(CircleShape)
                                                                                        .background(Color(colorValue.toInt()))
                                                                                        .border(if (selectedAccent == colorValue) 3.dp else 1.dp,
                                                                                            if (selectedAccent == colorValue) Foreground else Color.White.copy(alpha = 0.35f), CircleShape)
                                                                                        .clickable {
                                                                                            if (selectedTheme == "light") {
                                                                                                lightAccent = colorValue
                                                                                                lightAccentInput = themeColorHex(colorValue)
                                                                                                themePrefs.edit().putLong("lightAccent", colorValue).apply()
                                                                                            } else {
                                                                                                darkAccent = colorValue
                                                                                                darkAccentInput = themeColorHex(colorValue)
                                                                                                themePrefs.edit().putLong("darkAccent", colorValue).apply()
                                                                                            }
                                                                                        },
                                                                                    contentAlignment = Alignment.Center
                                                                                ) {
                                                                                    if (selectedAccent == colorValue) Text("✓", color = if (colorValue == 0xFFFFFFFFL) Color.Black else Color.White, fontWeight = FontWeight.Bold)
                                                                                }
                                                                            }
                                                                        }
                                                                    }
                                                                }
                                                                GradientColorField(
                                                                    label = "HEX",
                                                                    value = if (selectedTheme == "light") lightAccentInput else darkAccentInput,
                                                                    onValueChange = { raw ->
                                                                        if (selectedTheme == "light") {
                                                                            lightAccentInput = raw
                                                                            parseThemeColor(raw)?.let { parsed ->
                                                                                lightAccent = parsed
                                                                                themePrefs.edit().putLong("lightAccent", parsed).apply()
                                                                            }
                                                                        } else {
                                                                            darkAccentInput = raw
                                                                            parseThemeColor(raw)?.let { parsed ->
                                                                                darkAccent = parsed
                                                                                themePrefs.edit().putLong("darkAccent", parsed).apply()
                                                                            }
                                                                        }
                                                                    },
                                                                    color = selectedAccent
                                                                )
                                                            }
                                                            Spacer(Modifier.height(16.dp))
                                                            Text(stringResource(R.string.theme_custom_gradient), color = Foreground, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                                            Text(stringResource(R.string.theme_color_hex_hint), color = Muted, fontSize = 11.sp)
                                                            GradientColorField(
                                                                stringResource(R.string.theme_gradient_first),
                                                                gradientStartInput,
                                                                { raw ->
                                                                    gradientStartInput = raw
                                                                    parseThemeColor(raw)?.let { parsed ->
                                                                        gradientStartColor = parsed
                                                                        themePrefs.edit().putLong("gradient_start", parsed).apply()
                                                                    }
                                                                },
                                                                gradientStartColor
                                                            )
                                                            GradientColorField(
                                                                stringResource(R.string.theme_gradient_second),
                                                                gradientMiddleInput,
                                                                { raw ->
                                                                    gradientMiddleInput = raw
                                                                    parseThemeColor(raw)?.let { parsed ->
                                                                        gradientMiddleColor = parsed
                                                                        themePrefs.edit().putLong("gradient_middle", parsed).apply()
                                                                    }
                                                                },
                                                                gradientMiddleColor
                                                            )
                                                            GradientColorField(
                                                                stringResource(R.string.theme_gradient_third),
                                                                gradientEndInput,
                                                                { raw ->
                                                                    gradientEndInput = raw
                                                                    parseThemeColor(raw)?.let { parsed ->
                                                                        gradientEndColor = parsed
                                                                        themePrefs.edit().putLong("gradient_end", parsed).apply()
                                                                    }
                                                                },
                                                                gradientEndColor
                                                            )
                                                        }
                            Panel(stringResource(R.string.typography_title), accent = true, stableKey = "panel_typography_settings") {
                                TypographySettingsScreen(
                                    selectedFontId = selectedFontId,
                                    fontSizePercent = fontSizePercent,
                                    onFontSelected = { id ->
                                        selectedFontId = id
                                        typographyPrefs.edit().putString("family", id).apply()
                                    },
                                    onFontSizeChanged = { value ->
                                        fontSizePercent = value.coerceIn(80, 140)
                                        typographyPrefs.edit().putInt("size_percent", fontSizePercent).apply()
                                    }
                                )
                            }
                            Panel(stringResource(R.string.player_visualizer_title), stableKey = "panel_player_visualizer_title") {
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        stringResource(R.string.player_visualizer_description),
                                        color = Muted,
                                        fontSize = 12.sp,
                                        lineHeight = 17.sp,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Switch(
                                        checked = visualizerEnabled,
                                        onCheckedChange = { enabled ->
                                            visualizerEnabled = enabled
                                            playerPrefs.edit().putBoolean("visualizer_enabled", enabled).apply()
                                        }
                                    )
                                }
                            }
                        }
                        "settings_presence" -> {
                            PageHeading(stringResource(R.string.settings_section_presence), stringResource(R.string.settings_title))
                            TextButton(onClick = { navigateBack() }) { Text("‹  " + stringResource(R.string.settings_title), color = AccentText) }
                                                        Panel(stringResource(R.string.discord_presence_title), stableKey = "panel_discord_presence_title") {
                                                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                                                Text(stringResource(R.string.discord_presence_enable), color = Foreground, modifier = Modifier.weight(1f))
                                                                Switch(checked = discordPresenceEnabled, onCheckedChange = {
                                                                    discordPresenceEnabled = it
                                                                    DiscordPresenceRuntime.setEnabled(it, prefs)
                                                                })
                                                            }
                                                            Text(discordPresenceStatus, color = Muted, fontSize = 11.sp)
                                                        }
                                                        Panel(stringResource(R.string.automation), stableKey = "panel_automation") {
                                                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                                                Text(stringResource(R.string.auto_track_draft_description), color = Foreground, modifier = Modifier.weight(1f))
                                                                Switch(checked = autoTrackDraft, onCheckedChange = {
                                                                    autoTrackDraft = it
                                                                    prefs.edit().putBoolean("autoTrackDraft", it).apply()
                                                                })
                                                            }
                                                        }
                        }
                        "settings_statistics" -> {
                            PageHeading(stringResource(R.string.settings_section_statistics), stringResource(R.string.settings_title))
                            TextButton(onClick = { navigateBack() }) { Text("‹  " + stringResource(R.string.settings_title), color = AccentText) }
                                                        Panel(stringResource(R.string.statistics_tab), stableKey = "panel_statistics_tab") {
                                                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                                                Text(stringResource(R.string.settings_collect_statistics), color = Foreground, modifier = Modifier.weight(1f))
                                                                Switch(checked = collectStatistics, onCheckedChange = {
                                                                    collectStatistics = it
                                                                    prefs.edit().putBoolean("collect_statistics", it).apply()
                                                                })
                                                            }
                                                            GradientButton(stringResource(R.string.statistics_tab)) { navigateToPage("stats") }
                                                            GradientButton(stringResource(R.string.wrapped_archive_title)) { navigateToPage("my_wrappeds") }
                                                        }
                        }
                        "settings_apps" -> {
                            PageHeading(stringResource(R.string.settings_section_apps), stringResource(R.string.settings_title))
                            TextButton(onClick = { navigateBack() }) { Text("‹  " + stringResource(R.string.settings_title), color = AccentText) }
                                                        Panel(stringResource(R.string.settings_app_allowlist), stableKey = "panel_settings_app_allowlist") {
                                                            var enabled by remember { mutableStateOf(prefs.getBoolean("whitelist_enabled", false)) }
                                                            var allowed by remember { mutableStateOf(prefs.getStringSet("whitelist_packages", emptySet()).orEmpty().toSet()) }
                                                            var query by remember { mutableStateOf("") }
                                                            val apps = remember {
                                                                val pm = context.packageManager
                                                                pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
                                                                    .map { it.activityInfo.packageName to it.loadLabel(pm).toString() }
                                                                    .distinctBy { it.first }.sortedBy { it.second.lowercase() }
                                                            }
                                                            var appsMenuExpanded by remember { mutableStateOf(false) }
                                                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                                                Text(stringResource(R.string.settings_only_selected_apps), color = Foreground, modifier = Modifier.weight(1f))
                                                                Switch(checked = enabled, onCheckedChange = {
                                                                    enabled = it
                                                                    prefs.edit().putBoolean("whitelist_enabled", it).apply()
                                                                    appsMenuExpanded = it
                                                                })
                                                            }
                                                            if (enabled) {
                                                                Column {
                                                                    Row(
                                                                        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                                                                            .background(Glass).clickable { appsMenuExpanded = !appsMenuExpanded }
                                                                            .padding(horizontal = 12.dp, vertical = 11.dp),
                                                                        verticalAlignment = Alignment.CenterVertically,
                                                                        horizontalArrangement = Arrangement.SpaceBetween
                                                                    ) {
                                                                        Text(stringResource(R.string.settings_app_allowlist) + " · " + allowed.size, color = Foreground)
                                                                        Text("⌄", color = AccentText)
                                                                    }
                                                                    AnimatedVisibility(visible = appsMenuExpanded, enter = fadeIn(tween(240, easing = androidx.compose.animation.core.FastOutSlowInEasing)) + expandVertically(tween(300, easing = androidx.compose.animation.core.FastOutSlowInEasing)), exit = fadeOut(tween(180, easing = androidx.compose.animation.core.FastOutSlowInEasing)) + shrinkVertically(tween(260, easing = androidx.compose.animation.core.FastOutSlowInEasing))) {
                                                                        Column(Modifier.fillMaxWidth().heightIn(max = 420.dp).clip(RoundedCornerShape(16.dp)).background(Glass).border(1.dp, standardThemeOutline(), RoundedCornerShape(16.dp)).padding(8.dp)) {
                                                                            OutlinedTextField(value = query, onValueChange = { query = it }, label = { Text(stringResource(R.string.search)) }, modifier = Modifier.fillMaxWidth(), singleLine = true, colors = fieldColors())
                                                                            Column(Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState())) {
                                                                                apps.filter { it.second.contains(query, true) || it.first.contains(query, true) }.forEach { (pkg, label) ->
                                                                                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable {
                                                                                        allowed = if (pkg in allowed) allowed - pkg else allowed + pkg
                                                                                        prefs.edit().putStringSet("whitelist_packages", allowed).apply()
                                                                                    }.padding(horizontal = 8.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                                                                                        Checkbox(checked = pkg in allowed, onCheckedChange = {
                                                                                            allowed = if (it) allowed + pkg else allowed - pkg
                                                                                            prefs.edit().putStringSet("whitelist_packages", allowed).apply()
                                                                                        })
                                                                                        Text(label, color = Foreground)
                                                                                    }
                                                                                }
                                                                            }
                                                                        }
                                                                    }
                                                                }
                                                            }
                                                        }
                        }
                        "settings_account" -> {
                            PageHeading(stringResource(R.string.settings_section_account), stringResource(R.string.settings_title))
                            TextButton(onClick = { navigateBack() }) { Text("‹  " + stringResource(R.string.settings_title), color = AccentText) }
                                                        Panel(stringResource(R.string.settings_notifications), stableKey = "panel_settings_notifications") {
                                                            GradientButton(stringResource(R.string.settings_android_notification_settings)) {
                                                                context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
                                                            }
                                                        }
                                                        Panel(stringResource(R.string.account_title), stableKey = "panel_account_title") {
                                                            GradientButton(stringResource(R.string.account_title)) { navigateToPage("account") }
                                                        }
                        }
                        "settings_about" -> {
                            PageHeading(stringResource(R.string.settings_section_about), stringResource(R.string.settings_title))
                            TextButton(onClick = { navigateBack() }) { Text("‹  " + stringResource(R.string.settings_title), color = AccentText) }
                                                        Panel(stringResource(R.string.about_tab).uppercase(), stableKey = "panel_about_tab") {
                                                            Text(appBrandName, color = Foreground, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                                                            Text(stringResource(R.string.about_description), color = Muted, fontSize = 13.sp, lineHeight = 19.sp)
                                                            Text(BuildConfig.VERSION_NAME + " • " + stringResource(if (BuildConfig.BUILD_TYPE == "debug") R.string.build_type_debug else R.string.build_type_release) + " • Android 14+", color = AccentText, fontSize = 11.sp)
                                                            Spacer(Modifier.height(10.dp))
                                                            Text(stringResource(R.string.installations), color = Muted, fontSize = 11.sp)
                                                            Text(if (installCountLoading) stringResource(R.string.installations_loading) else installCount?.toString() ?: stringResource(R.string.installations_unavailable), color = AccentText, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                                                            Spacer(Modifier.height(8.dp))
                                                            Text(stringResource(R.string.unique_users), color = Muted, fontSize = 11.sp)
                                                            Text(if (uniqueDeviceCountLoading) stringResource(R.string.installations_loading) else uniqueDeviceCount?.toString() ?: stringResource(R.string.installations_unavailable), color = AccentText, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                                                        }
                                                        Panel(stringResource(R.string.diagnostics_title), accent = true, stableKey = "panel_diagnostics_title") {
                                                            Text(stringResource(R.string.diagnostics_description), color = Muted, fontSize = 11.sp, lineHeight = 16.sp)
                                                            Spacer(Modifier.height(9.dp))
                                                            GradientButton(stringResource(R.string.diagnostics_test_full_payload)) {
                                                                val sent = DiscordPresenceRuntime.testPlayingCompatibility()
                                                                diagnosticsExportMessage = if (sent) context.getString(R.string.diagnostics_test_full_payload_success) else context.getString(R.string.diagnostics_test_unavailable_basic)
                                                            }
                                                            Spacer(Modifier.height(7.dp))
                                                            GradientButton(stringResource(R.string.diagnostics_test_timestamps)) {
                                                                val sent = DiscordPresenceRuntime.testPlayingCompatibility(diagnosticField = "timestamps")
                                                                diagnosticsExportMessage = if (sent) context.getString(R.string.diagnostics_test_timestamps_success) else context.getString(R.string.diagnostics_test_unavailable_basic)
                                                            }
                                                            Spacer(Modifier.height(7.dp))
                                                            GradientButton(stringResource(R.string.diagnostics_test_artwork)) {
                                                                val sent = DiscordPresenceRuntime.testPlayingCompatibility(diagnosticField = "artwork")
                                                                diagnosticsExportMessage = if (sent) context.getString(R.string.diagnostics_test_artwork_success) else context.getString(R.string.diagnostics_test_unavailable_basic)
                                                            }
                                                            Spacer(Modifier.height(7.dp))
                                                            GradientButton(stringResource(R.string.diagnostics_test_album)) {
                                                                val sent = DiscordPresenceRuntime.testPlayingCompatibility(diagnosticField = "album")
                                                                diagnosticsExportMessage = if (sent) context.getString(R.string.diagnostics_test_album_success) else context.getString(R.string.diagnostics_test_unavailable_basic)
                                                            }
                                                            Spacer(Modifier.height(7.dp))
                                                            GradientButton(stringResource(R.string.diagnostics_test_button)) {
                                                                val sent = DiscordPresenceRuntime.testPlayingCompatibility(diagnosticField = "button")
                                                                diagnosticsExportMessage = if (sent) context.getString(R.string.diagnostics_test_button_success) else context.getString(R.string.diagnostics_test_button_unavailable)
                                                            }
                                                            Spacer(Modifier.height(7.dp))
                                                            GradientButton(stringResource(R.string.diagnostics_test_minimal)) {
                                                                val sent = DiscordPresenceRuntime.testPlayingCompatibility(forcePlayingActivity = false, minimalPayload = true)
                                                                diagnosticsExportMessage = if (sent) context.getString(R.string.diagnostics_test_minimal_success) else context.getString(R.string.diagnostics_test_unavailable_basic)
                                                            }
                                                            Spacer(Modifier.height(7.dp))
                                                            GradientButton(stringResource(R.string.diagnostics_export)) {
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
                                                                    runtimeState = DiscordPresenceRuntime.diagnosticsState(),
                                                                    environmentInfo = listOf(
                                                                        "Android release: " + android.os.Build.VERSION.RELEASE,
                                                                        "Android API: " + android.os.Build.VERSION.SDK_INT,
                                                                        "Manufacturer: " + android.os.Build.MANUFACTURER,
                                                                        "Device model: " + android.os.Build.MODEL,
                                                                        "Supported ABIs: " + android.os.Build.SUPPORTED_ABIS.joinToString(),
                                                                        "Notification listener access: " + listenerAccess
                                                                    ).joinToString("\n")
                                                                )
                                                                pendingDiagnosticsText += "\n\n" + AppDiagnostics.buildReport(context, listenerAccess)
                                                                createDiagnosticsLauncher.launch(appBrandName + "-diagnostics.txt")
                                                            }
                                                            if (diagnosticsExportMessage.isNotBlank()) Text(diagnosticsExportMessage, color = SuccessText, fontSize = 11.sp)
                                                        }
                                                        Panel(stringResource(R.string.legal_documents_title), accent = true, stableKey = "panel_legal_documents_title") {
                                                            Text(stringResource(R.string.legal_documents_description), color = Muted, fontSize = 12.sp, lineHeight = 17.sp)
                                                            Spacer(Modifier.height(8.dp))
                                                            GradientButton(stringResource(R.string.legal_privacy_policy)) { openLegalDocument(PRIVACY_POLICY_URL) }
                                                            GradientButton(stringResource(R.string.legal_terms_of_use)) { openLegalDocument(TERMS_OF_USE_URL) }
                                                            GradientButton(stringResource(R.string.legal_license_copyright)) { openLegalDocument(LICENSE_URL) }
                                                        }

                        }
                        "home" -> {
                            PageHeading(stringResource(R.string.home_tab), stringResource(R.string.about_tagline))
                            if (java.time.LocalDate.now().monthValue == 12) {
                                WrappedHomeCard { navigateToPage("wrapped") }
                            }
                            Row(Modifier.fillMaxWidth().background(Glass, RoundedCornerShape(19.dp))
                                .border(1.dp, Color.White.copy(alpha = .10f), RoundedCornerShape(19.dp)).padding(4.dp)) {
                                PageButton(stringResource(R.string.home_tab), true, Modifier.weight(1f)) { navigateToPage("home") }
                                PageButton(stringResource(R.string.editor_tab), false, Modifier.weight(1f)) { navigateToPage("editor") }
                            }
                            Panel(stringResource(R.string.music_access_title).uppercase(), accent = true, stableKey = "panel_music_access_title") {
                                Text(stringResource(if (listenerAccess) R.string.music_access_enabled else R.string.music_access_disabled),
                                    color = if (listenerAccess) SuccessText else WarningText, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                                Spacer(Modifier.height(6.dp))
                                Text(stringResource(R.string.music_access_description), color = Muted, fontSize = 12.sp, lineHeight = 18.sp)
                                Spacer(Modifier.height(14.dp))
                                GradientButton(stringResource(R.string.grant_access), onOpenNotificationSettings)
                            }
                            Panel(stringResource(R.string.background_activity_title).uppercase(), accent = true, stableKey = "panel_background_activity_title") {
                                Text(
                                    stringResource(if (batteryOptimizationIgnored) R.string.background_activity_enabled else R.string.background_activity_limited),
                                    color = if (batteryOptimizationIgnored) SuccessText else WarningText,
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
                            Panel(stringResource(R.string.now_playing).uppercase(), stableKey = "panel_now_playing") {
                                if (!listenerAccess || track == null) {
                                    Text(stringResource(R.string.nothing_playing), color = Foreground, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                                } else {
                                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                        if (track?.artwork != null) {
                                            Image(
                                                bitmap = track!!.artwork!!.asImageBitmap(),
                                                contentDescription = stringResource(R.string.album_artwork),
                                                modifier = Modifier.size(76.dp).clip(RoundedCornerShape(13.dp)),
                                                contentScale = ContentScale.Crop
                                            )
                                        } else {
                                            MusicArtworkPlaceholder(Modifier.size(76.dp))
                                        }
                                        Column(Modifier.weight(1f)) {
                                            Text(track?.title?.ifBlank { context.getString(R.string.unknown_track) } ?: "", color = Foreground, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                                            Text(track?.artist?.ifBlank { context.getString(R.string.unknown_artist) } ?: "", color = Muted, fontSize = 13.sp)
                                            if (!track?.album.isNullOrBlank()) Text(track?.album.orEmpty(), color = Muted, fontSize = 11.sp)
                                            Text(stringResource(if (track?.isPlaying == true) R.string.playing else R.string.paused), color = AccentText, fontSize = 11.sp)
                                        }
                                    }
                                    val durationMs = track?.durationMs ?: 0L
                                    val positionMs = track?.positionMs ?: 0L
                                    if (durationMs > 0L) {
                                        Spacer(Modifier.height(5.dp))
                                        LinearProgressIndicator(
                                            progress = { (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) },
                                            modifier = Modifier.fillMaxWidth(),
                                            color = MaterialTheme.colorScheme.secondary,
                                            trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = .14f)
                                        )
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                            Text(formatTrackTime(positionMs), color = Muted, fontSize = 10.sp)
                                            Text(formatTrackTime(durationMs), color = Muted, fontSize = 10.sp)
                                        }
                                    }
                                }
                            }
                            Text(stringResource(R.string.workspace).uppercase(), color = Muted, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
                            FeatureCard(stringResource(R.string.music_presence), stringResource(R.string.music_presence_desc), "♫", stringResource(R.string.home_feature_media)) {
                                discordPresenceEnabled = true
                                DiscordPresenceRuntime.setEnabled(true, prefs)
                                navigateToPage("automation")
                            }
                            FeatureCard(stringResource(R.string.custom_presence), stringResource(R.string.custom_presence_desc), "✦", stringResource(R.string.home_feature_editor)) { navigateToPage("editor") }
                            FeatureCard(stringResource(R.string.automation), stringResource(R.string.automation_desc), "⌁", stringResource(R.string.home_feature_rules)) { navigateToPage("automation") }
                            GradientButton(stringResource(R.string.connect_with_us)) { navigateToPage("contact") }
                        }
                        "wrapped" -> {
                            PageHeading(stringResource(R.string.wrapped_title), stringResource(R.string.wrapped_live_caption))
                            TextButton(onClick = { navigateBack() }) { Text("‹  " + stringResource(R.string.home_tab), color = AccentText) }
                            WrappedStoryScreen(ListeningStatsStore.wrappedForYear(java.time.LocalDate.now().year))
                        }
                        "my_wrappeds" -> {
                            PageHeading(stringResource(R.string.wrapped_archive_title), stringResource(R.string.settings_title))
                            TextButton(onClick = { navigateBack() }) { Text("‹  " + stringResource(R.string.settings_section_statistics), color = AccentText) }
                            MyWrappedsScreen { year ->
                                selectedWrappedYear = year
                                navigateToPage("wrapped_archive")
                            }
                        }
                        "wrapped_archive" -> {
                            PageHeading(stringResource(R.string.wrapped_title), stringResource(R.string.wrapped_archived_caption))
                            TextButton(onClick = { navigateBack() }) { Text("‹  " + stringResource(R.string.wrapped_archive_title), color = AccentText) }
                            val archived = ListeningStatsStore.archivedWrapped(selectedWrappedYear)
                            if (archived != null) WrappedStoryScreen(archived, archived = true)
                            else Text(stringResource(R.string.wrapped_archive_missing), color = Muted, fontSize = 12.sp)
                        }
                        "contact" -> {
                            PageHeading(stringResource(R.string.connect_with_us), stringResource(R.string.connect_with_us_description))
                            Panel(stringResource(R.string.connect_with_us).uppercase(), accent = true, stableKey = "panel_connect_with_us") {
                                                            Text(stringResource(R.string.connect_with_us_description), color = Muted, fontSize = 12.sp, lineHeight = 17.sp)
                                                            Spacer(Modifier.height(8.dp))
                                                            GradientButton(stringResource(R.string.contact_me_telegram)) {
                                                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://t.me/+79871360335")))
                                                            }
                                                            GradientButton(stringResource(R.string.join_community_discord)) {
                                                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://discord.gg/rYqGXWRbfJ")))
                                                            }
                                                        }
                        }
                        "editor" -> {
                            PageHeading(stringResource(R.string.editor_title), stringResource(R.string.editor_description))
                            Panel(stringResource(R.string.presence_preview).uppercase(), stableKey = "panel_presence_preview") {
                                Text(appName.ifBlank { stringResource(R.string.application_name) }, color = Foreground, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                                Text(stringResource(R.string.playing_status), color = AccentText, fontSize = 10.sp)
                                Spacer(Modifier.height(7.dp))
                                Text(details.ifBlank { stringResource(R.string.details_placeholder) }, color = Foreground, fontSize = 13.sp)
                                Text(state.ifBlank { stringResource(R.string.state_placeholder) }, color = Muted, fontSize = 12.sp)
                                Spacer(Modifier.height(9.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    ImageKeyPreview(largeImage.ifBlank { "LARGE" })
                                    if (smallImage.isNotBlank()) ImageKeyPreview(smallImage)
                                }
                            }
                            EditorField(stringResource(R.string.profile_name_field), profileName, { profileName = it; saved = false })
                            Box {
                                GradientButton(stringResource(R.string.load_profile)) { profilesExpanded = !profilesExpanded }
                                DropdownMenu(
                                    expanded = profilesExpanded,
                                    onDismissRequest = { profilesExpanded = false },
                                    modifier = Modifier
                                        .widthIn(min = 190.dp, max = 280.dp)
                                        .background(surfaceGradient(listOf(Glass, Deep, Glass)), RoundedCornerShape(18.dp))
                                        .border(1.dp, standardThemeOutline(), RoundedCornerShape(18.dp)),
                                    shape = RoundedCornerShape(18.dp),
                                    containerColor = Color.Transparent,
                                    tonalElevation = 0.dp,
                                    shadowElevation = 16.dp
                                ) {
                                    if (profileNames.isEmpty()) DropdownMenuItem(text = { Text(stringResource(R.string.no_profiles)) }, onClick = { profilesExpanded = false })
                                    else profileNames.forEach { name ->
                                        DropdownMenuItem(text = { Text(name) }, onClick = {
                                            val json = prefs.getString("profile:" + name, null)
                                            if (json != null) {
                                                val data = ensureProfileMetadata(prefs, name, json, localDeviceId)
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
                                    .put("modifiedByDeviceId", localDeviceId)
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
                            Panel(stringResource(R.string.profile_backup_title).uppercase(), accent = true, stableKey = "panel_profile_backup_title") {
                                Text(stringResource(R.string.profile_backup_description), color = Muted, fontSize = 11.sp, lineHeight = 16.sp)
                                Spacer(Modifier.height(10.dp))
                                GradientButton(stringResource(R.string.export_profiles)) {
                                    try {
                                        val exported = org.json.JSONArray()
                                        profileNames.forEach { name ->
                                            val raw = prefs.getString("profile:" + name, null)
                                            if (raw != null) {
                                                val data = ensureProfileMetadata(prefs, name, raw, localDeviceId)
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
                                    Text(transferMessage, color = SuccessText, fontSize = 11.sp)
                                }
                            }
                            if (profileNames.isEmpty()) Panel(stringResource(R.string.profiles_tab).uppercase(), stableKey = "panel_profiles_tab") {
                                Text(stringResource(R.string.no_profiles), color = Muted, fontSize = 13.sp)
                                GradientButton(stringResource(R.string.editor_tab)) { navigateToPage("editor") }
                            } else profileNames.forEach { name ->
                                val isActive = name == activeProfile
                                Panel(name, accent = isActive, stableKey = "profile_" + name) {
                                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                        Text(stringResource(R.string.saved_profile_local), color = Muted, fontSize = 11.sp, modifier = Modifier.weight(1f))
                                        if (isActive) Text(stringResource(R.string.active_profile), color = SuccessText, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                    }
                                    Spacer(Modifier.height(10.dp))
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                                        TextButton(onClick = {
                                            val json = prefs.getString("profile:" + name, null)
                                            if (json != null) {
                                                val data = ensureProfileMetadata(prefs, name, json, localDeviceId)
                                                profileName = name
                                                activeProfile = name
                                                prefs.edit().putString("activeProfile", name).apply()
                                                appName = data.optString("appName", appBrandName)
                                                details = data.optString("details", "")
                                                state = data.optString("state", "")
                                                largeImage = data.optString("largeImage", "")
                                                smallImage = data.optString("smallImage", "")
                                                saved = true
                                                navigateToPage("editor")
                                            }
                                        }) { Text(stringResource(R.string.open_profile), color = Foreground) }
                                        TextButton(onClick = {
                                            val source = prefs.getString("profile:" + name, null)
                                            if (source != null) {
                                                val original = ensureProfileMetadata(prefs, name, source, localDeviceId)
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
                                                    .put("modifiedByDeviceId", localDeviceId)
                                                prefs.edit().putString("profile:" + copyName, duplicate.toString())
                                                    .putStringSet("profiles", updated.toSet()).apply()
                                                profileNames = updated
                                            }
                                        }) { Text(stringResource(R.string.duplicate_profile), color = MaterialTheme.colorScheme.primary) }
                                    }
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                                        TextButton(onClick = { renameTarget = name; renameValue = name }) {
                                            Text(stringResource(R.string.rename_profile), color = MaterialTheme.colorScheme.primary)
                                        }
                                        TextButton(onClick = { deleteTarget = name }) {
                                            Text(stringResource(R.string.delete_profile), color = MaterialTheme.colorScheme.error)
                                        }
                                    }
                                }
                            }
                            GradientButton(stringResource(R.string.editor_tab)) { navigateToPage("editor") }
                        }
                        "automation" -> {
                            PageHeading(stringResource(R.string.automation), stringResource(R.string.automation_screen_description))
                            Panel(stringResource(R.string.track_automation_title).uppercase(), accent = true, stableKey = "panel_track_automation_title") {
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(stringResource(R.string.auto_track_draft), color = Foreground, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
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
                            Panel(stringResource(R.string.discord_presence_title).uppercase(), accent = true, stableKey = "panel_discord_presence_title") {
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(stringResource(R.string.discord_presence_enable), color = Foreground, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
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
                                Text(discordPresenceStatus, color = if (discordPresenceEnabled) SuccessText else Muted, fontSize = 11.sp, lineHeight = 16.sp)
                            }
                            Panel(stringResource(R.string.rule_behavior_title).uppercase(), stableKey = "panel_rule_behavior_title") {
                                Text(stringResource(R.string.rule_behavior_description), color = Muted, fontSize = 12.sp, lineHeight = 18.sp)
                                Spacer(Modifier.height(10.dp))
                                Text(stringResource(R.string.rule_trigger_label), color = AccentText, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                Text(stringResource(R.string.rule_trigger_value), color = Foreground, fontSize = 13.sp)
                                Spacer(Modifier.height(8.dp))
                                Text(stringResource(R.string.rule_action_label), color = AccentText, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                Text(stringResource(R.string.rule_action_value), color = Foreground, fontSize = 13.sp)
                            }
                            Panel(stringResource(R.string.automation_status_title).uppercase(), stableKey = "panel_automation_status_title") {
                                Text(
                                    stringResource(if (autoTrackDraft) R.string.automation_enabled else R.string.automation_disabled),
                                    color = if (autoTrackDraft) SuccessText else Muted,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(stringResource(R.string.automation_local_note), color = Muted, fontSize = 11.sp, lineHeight = 16.sp)
                            }
                        }
                        "stats" -> {
                            PageHeading(stringResource(R.string.statistics_tab), stringResource(R.string.statistics_description))
                            ListeningStreakCard()
                            Spacer(Modifier.height(12.dp))
                            ListeningStatisticsScreen()
                        }
                        "account" -> {
                            PageHeading(stringResource(R.string.account_title), stringResource(R.string.account_description))
                            Panel(stringResource(R.string.account_google_title).uppercase(), accent = true, stableKey = "panel_account_google_title") {
                                if (accountSession == null) {
                                    Text(stringResource(R.string.account_not_connected), color = Muted, fontSize = 12.sp, lineHeight = 17.sp)
                                    Spacer(Modifier.height(10.dp))
                                    GradientButton(stringResource(R.string.account_google_sign_in), onClick = {
                                        runCatching {
                                            val request = accountClient.createGoogleOAuthRequest(SupabaseAccountClient.REDIRECT_URI)
                                            context.getSharedPreferences("rmusence_oauth", Context.MODE_PRIVATE).edit().putString("pkce_verifier", request.verifier).apply()
                                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(request.url)))
                                        }.onFailure { showAccountNotice(context.getString(R.string.google_sign_in_start_failed)) }
                                    })
                                } else {
                                    Text(accountSession?.email ?: accountSession?.userId.orEmpty(), color = Foreground, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                                    Text(stringResource(R.string.account_connected), color = SuccessText, fontSize = 11.sp)
                                    Spacer(Modifier.height(10.dp))
                                    GradientButton(stringResource(R.string.account_upload_history), onClick = {
                                        if (!accountBusy) {
                                            accountBusy = true
                                            val session = accountSession!!
                                            accountScope?.launch {
                                                try {
                                                    val history = withContext(Dispatchers.IO) { ListeningStatsStore.exportHistoryJson() }
                                                    withContext(Dispatchers.IO) { accountClient.saveListeningHistoryAsDays(session, history) }
                                                    context.getSharedPreferences("rmusence_cloud_sync", Context.MODE_PRIVATE)
                                                        .edit().putBoolean("enabled:${session.userId}", true).apply()
                                                    showAccountNotice(context.getString(R.string.account_uploaded))
                                                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) { showAccountFailure(context.getString(R.string.account_sync_failed), error) }
                                                finally { accountBusy = false }
                                            }
                                        }
                                    })
                                    GradientButton(stringResource(R.string.account_restore_history), onClick = {
                                        if (!accountBusy) {
                                            accountBusy = true
                                            val session = accountSession!!
                                            accountScope?.launch {
                                                try {
                                                    val history = withContext(Dispatchers.IO) { accountClient.loadListeningHistory(session) }
                                                    val restored = history != null && ListeningStatsStore.importHistoryJson(history)
                                                    if (restored) context.getSharedPreferences("rmusence_cloud_sync", Context.MODE_PRIVATE)
                                                        .edit().putBoolean("enabled:${session.userId}", true).apply()
                                                    showAccountNotice(if (restored) context.getString(R.string.account_restored) else context.getString(R.string.account_no_cloud_history))
                                                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) { showAccountFailure(context.getString(R.string.account_sync_failed), error) }
                                                finally { accountBusy = false }
                                            }
                                        }
                                    })
                                    GradientButton(stringResource(R.string.account_sign_out), onClick = {
                                        AndroidAccountSessionStore.clear(context)
                                        accountSession = null
                                        showAccountNotice(context.getString(R.string.account_signed_out))
                                    })
                                    GradientButton(stringResource(R.string.account_delete_cloud), onClick = {
                                        if (!accountBusy) {
                                            accountBusy = true
                                            val session = accountSession!!
                                            accountScope?.launch {
                                                try {
                                                    withContext(Dispatchers.IO) { accountClient.deleteMyCloudData(session) }
                                                    context.getSharedPreferences("rmusence_cloud_sync", Context.MODE_PRIVATE)
                                                        .edit().remove("enabled:${session.userId}").apply()
                                                    AndroidAccountSessionStore.clear(context)
                                                    accountSession = null
                                                    showAccountNotice(context.getString(R.string.account_cloud_deleted))
                                                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) { showAccountNotice(context.getString(R.string.account_delete_failed)) }
                                                finally { accountBusy = false }
                                            }
                                        }
                                    })
                                }
                            }
                            if (accountBusy) LinearProgressIndicator(Modifier.fillMaxWidth(), color = Magenta)
                        }
                        "about" -> { navigateToPage("settings") }
                        else -> {}
                        }
}
                        }
                    }
                    if (page != "player") Spacer(Modifier.height(8.dp))
                    }
                }
                if (page != "player") {
                    libraryPlaybackState?.let { playback ->
                        PersonalLibraryMiniPlayer(
                            state = playback,
                            onOpen = { navigateToPage("player") },
                            onToggle = { libraryPlayback.toggle() },
                            onDismiss = {
                                // Dismissing the mini-player must not navigate or mutate
                                // the page history: it is a global overlay, not a page.
                                libraryPlayback.stop()
                            }
                        )
                        Spacer(Modifier.height(8.dp))
                    }
                }
                BottomNavigation(page = page, onSelect = { navigateToPage(it) })
            }
        }
    }
    ReleaseUpdatePrompt()

    if (deleteTarget != null) {
        val target = deleteTarget!!
        RMusenceDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text(stringResource(R.string.delete_profile), color = Foreground) },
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
                    Text(stringResource(R.string.delete_profile), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) {
                    Text(stringResource(R.string.cancel), color = Muted)
                }
            },
        )
    }
    if (renameTarget != null) {
        RMusenceDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text(stringResource(R.string.rename_profile), color = Foreground) },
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
                }) { Text(stringResource(R.string.rename_profile), color = MaterialTheme.colorScheme.primary) }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) { Text(stringResource(R.string.cancel), color = Muted) }
            },
        )
    }
        }
    }
}



private data class AvailableRelease(
    val version: String,
    val versionCode: Int,
    val pageUrl: String
)


@Composable
private fun RMusenceDialog(
    onDismissRequest: () -> Unit,
    title: @Composable () -> Unit,
    text: @Composable () -> Unit,
    confirmButton: @Composable () -> Unit,
    dismissButton: (@Composable () -> Unit)? = null
) {
    val largeFontScale = LocalDensity.current.fontScale >= 1.1f
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        AnimatedVisibility(
            visible = true,
            enter = fadeIn(tween(210, easing = androidx.compose.animation.core.FastOutSlowInEasing)) +
                scaleIn(initialScale = 0.94f, animationSpec = tween(280, easing = androidx.compose.animation.core.FastOutSlowInEasing))
        ) {
            Box(
                Modifier
                    .fillMaxWidth(0.92f)
                    .widthIn(max = 440.dp)
                    .heightIn(max = 640.dp)
                    .clip(RoundedCornerShape(28.dp))
                    .background(
                        surfaceGradient(listOf(Glass, Deep, Glass)),
                        RoundedCornerShape(28.dp)
                    )
                    .border(1.dp, standardThemeOutline(), RoundedCornerShape(28.dp))
            ) {
                Column(
                    Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(22.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth(0.22f)
                            .height(4.dp)
                            .clip(CircleShape)
                            .background(
                                if (LocalAppearance.current == "cosmic") diagonal(listOf(Violet, Magenta, Red))
                                else standardThemeOutline()
                            )
                    )
                    ProvideTextStyle(
                        MaterialTheme.typography.titleLarge.copy(
                            color = Foreground,
                            fontWeight = FontWeight.Bold
                        )
                    ) { title() }
                    ProvideTextStyle(
                        MaterialTheme.typography.bodyMedium.copy(
                            color = Muted,
                            lineHeight = 20.sp
                        )
                    ) { text() }
                    BoxWithConstraints(Modifier.fillMaxWidth()) {
                        if (maxWidth < 340.dp || largeFontScale) {
                            Column(
                                Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.End,
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                dismissButton?.invoke()
                                confirmButton()
                            }
                        } else {
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                dismissButton?.invoke()
                                Spacer(Modifier.width(8.dp))
                                confirmButton()
                            }
                        }
                    }
                }
            }
        }
    }
}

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
        RMusenceDialog(
            onDismissRequest = { availableRelease = null },
            title = { Text(stringResource(R.string.update_available_title), color = Foreground) },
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
                    Text(stringResource(R.string.update_now), color = MaterialTheme.colorScheme.primary)
                }
            },
            dismissButton = {
                TextButton(onClick = { availableRelease = null }) {
                    Text(stringResource(R.string.update_later), color = Muted)
                }
            },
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
    val context = LocalContext.current
    val page = LocalCurrentPage.current
    val hiddenFlow = remember(context) { HiddenUiItems.observe(context) }
    val hiddenItems by hiddenFlow.collectAsState()
    val hasHiddenItems = !page.startsWith("settings") && hiddenItems.any { it.startsWith("$page|") }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, color = Foreground, fontSize = 25.sp, fontWeight = FontWeight.Bold, lineHeight = 30.sp)
        Text(subtitle, color = Muted, fontSize = 12.sp)
        if (hasHiddenItems) {
            TextButton(
                onClick = { HiddenUiItems.restorePage(context, page) },
                modifier = Modifier.align(Alignment.End)
            ) { Text(stringResource(R.string.restore_hidden_items), color = AccentText, fontSize = 11.sp) }
        }
    }
}

@Composable
private fun BottomNavigation(page: String, onSelect: (String) -> Unit) {
    val cosmic = LocalAppearance.current == "cosmic"
    val shape = RoundedCornerShape(20.dp)
    Row(Modifier.fillMaxWidth()
        .background(if (cosmic) surfaceGradient(listOf(Color(0xFF27103E), Color(0xFF1A102B), Color(0xFF3B102E))) else Brush.linearGradient(listOf(Glass, Glass)), shape)
        .border(1.dp, standardThemeOutline(), shape)
        .padding(horizontal = 4.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        BottomItem("⌂", stringResource(R.string.home_tab), "home", page, Modifier.weight(1f), onSelect)
        BottomItem("▣", stringResource(R.string.profiles_tab), "profiles", page, Modifier.weight(1f), onSelect)
        BottomItem("▥", stringResource(R.string.statistics_tab), "stats", page, Modifier.weight(1f), onSelect)
        BottomItem("♫", stringResource(R.string.library_title), "library", page, Modifier.weight(1f), onSelect)
    }
}

@Composable
private fun BottomItem(icon: String, label: String, target: String, page: String, modifier: Modifier, onSelect: (String) -> Unit) {
    val selected = page == target
    val cosmic = LocalAppearance.current == "cosmic"
    val shape = RoundedCornerShape(15.dp)
    Column(modifier.clip(shape)
        .background(if (selected) {
            if (cosmic) diagonal(listOf(Violet, Magenta, Red))
            else Brush.linearGradient(listOf(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.primary))
        } else Brush.linearGradient(listOf(Color.Transparent, Color.Transparent)))
        .clickable { onSelect(target) }
        .padding(horizontal = 3.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(icon, color = if (selected) Color.White else Foreground, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
        Text(label, color = if (selected) Color.White else Muted, fontSize = 9.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
}

private fun formatTrackTime(milliseconds: Long): String {
    val totalSeconds = milliseconds.coerceAtLeast(0L) / 1000L
    return "%d:%02d".format(totalSeconds / 60L, totalSeconds % 60L)
}

@Composable
private fun PageButton(label: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val cosmic = LocalAppearance.current == "cosmic"
    val shape = RoundedCornerShape(15.dp)
    Box(
        modifier = modifier
            .heightIn(min = 44.dp)
            .clip(shape)
            .background(
                when {
                    !selected -> Brush.linearGradient(listOf(Color.Transparent, Color.Transparent))
                    cosmic -> diagonal(listOf(Violet, Magenta, Red))
                    else -> Brush.linearGradient(listOf(MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.primaryContainer))
                }
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 11.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label,
            color = when {
                !selected -> Muted
                cosmic -> Color.White
                else -> MaterialTheme.colorScheme.primary
            },
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
    }
}

@Composable
private fun Panel(title: String, accent: Boolean = false, stableKey: String = title, content: @Composable ColumnScope.() -> Unit) {
    val context = LocalContext.current
    val page = LocalCurrentPage.current
    val hiddenFlow = remember(context) { HiddenUiItems.observe(context) }
    val hiddenItems by hiddenFlow.collectAsState()
    val hideable = !page.startsWith("settings")
    val panelKey = HiddenUiItems.key(page, HiddenUiItems.stableTitleKey(context, title))
    if (hideable && panelKey in hiddenItems) return
    Column(Modifier.fillMaxWidth()
        .background(if (accent) surfaceGradient(listOf(Color(0xCC30104F), Glass, Color(0xCC4A1238))) else surfaceGradient(listOf(Color(0xCC211632), Glass, Color(0xCC29132C))), RoundedCornerShape(24.dp))
        .border(1.dp, standardThemeOutline(), RoundedCornerShape(24.dp))
         .padding(if (LocalDensity.current.fontScale >= 1.1f) 14.dp else 18.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(title, color = Muted, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp, modifier = Modifier.weight(1f))
            if (hideable) {
                Text(
                    "×",
                    color = Muted,
                    fontSize = 18.sp,
                    modifier = Modifier.clip(CircleShape).clickable { HiddenUiItems.hide(context, panelKey) }
                        .padding(horizontal = 7.dp, vertical = 1.dp)
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        content()
    }
}

@Composable
private fun GradientButton(label: String, onClick: () -> Unit) {
    val cosmic = LocalAppearance.current == "cosmic"
    Button(onClick = onClick, colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent),
        shape = RoundedCornerShape(15.dp), modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
             .background(if (cosmic) diagonal(listOf(Violet, Magenta, Red)) else Brush.linearGradient(listOf(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.primary)), RoundedCornerShape(15.dp))) {
        Text(label, color = if (cosmic) Color.White else MaterialTheme.colorScheme.onPrimary, fontWeight = FontWeight.SemiBold)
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
        Text(value.take(7), color = Foreground, fontSize = 9.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun FeatureCard(title: String, description: String, symbol: String, tag: String, onClick: () -> Unit) {
    HideableUiSection(title, stableKey = "feature_" + symbol) {
    val largeFontScale = LocalDensity.current.fontScale >= 1.1f
    val cardModifier = Modifier.fillMaxWidth()
        .background(surfaceGradient(listOf(Color(0xCC28133C), Color(0xCC171126), Color(0xCC3B122D))), RoundedCornerShape(21.dp))
        .border(1.dp, standardThemeOutline(), RoundedCornerShape(21.dp))
        .clickable(onClick = onClick)
        .padding(16.dp)

    if (largeFontScale) {
        Column(cardModifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.background(diagonal(listOf(Violet, Magenta, Red)), RoundedCornerShape(15.dp)).padding(13.dp)) {
                    Text(symbol, color = Color.White, fontSize = 22.sp)
                }
                Text(title, color = Foreground, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            }
            Text(description, color = Muted, fontSize = 11.sp)
            Text("$tag  ›", color = AccentText, fontSize = 9.sp, fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.End))
        }
    } else {
        Row(cardModifier, verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.background(diagonal(listOf(Violet, Magenta, Red)), RoundedCornerShape(15.dp)).padding(13.dp)) {
                Text(symbol, color = Color.White, fontSize = 22.sp)
            }
            Column(Modifier.weight(1f).padding(start = 14.dp)) {
                Text(title, color = Foreground, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(3.dp))
                Text(description, color = Muted, fontSize = 11.sp)
            }
            Text("$tag  ›", color = AccentText, fontSize = 9.sp, fontWeight = FontWeight.Bold)
        }
    }
    }
}