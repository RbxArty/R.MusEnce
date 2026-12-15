package ru.rbarty.ymusence.presence

import android.app.Activity
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import ru.rbarty.ymusence.BuildConfig

/**
 * Thin Android adapter for Discord Social SDK's unauthenticated Rich Presence RPC.
 *
 * The official AAR is intentionally supplied as a local, non-committed dependency:
 * app/libs/discord_partner_sdk.aar
 */
class DiscordSocialSdkBridge(private val activity: Activity) : AutoCloseable {
    private var nativeHandle: Long = 0L
    var lastError: String? = null
        private set

    /**
     * Android 11+ hides packages unless they are declared in <queries>.
     * This is a diagnostic only: installed does not prove signed-in or connected.
     */
    val discordAppInstalled: Boolean
        get() = runCatching {
            activity.packageManager.getPackageInfo(
                "com.discord",
                PackageManager.PackageInfoFlags.of(0)
            )
            true
        }.getOrDefault(false)

    private val callbackHandler = Handler(Looper.getMainLooper())
    private val callbackPump = object : Runnable {
        override fun run() {
            val handle = nativeHandle
            if (handle != 0L) {
                runCatching { nativeRunCallbacks(handle) }
                callbackHandler.postDelayed(this, CALLBACK_INTERVAL_MS)
            }
        }
    }

    val isAvailable: Boolean
        get() = BuildConfig.DISCORD_SOCIAL_SDK_AVAILABLE

    fun initialize(): Boolean {
        if (!isAvailable) {
            lastError = "Discord Social SDK AAR is not installed."
            return false
        }
        if (nativeHandle != 0L) return true

        return try {
            // Loading this class initializes the SDK's own Android native library.
            val sdkInit = Class.forName("com.discord.socialsdk.DiscordSocialSdkInit")
            sdkInit.getMethod("setEngineActivity", Activity::class.java).invoke(null, activity)
            System.loadLibrary("ymusence_discord")
            nativeHandle = nativeCreate(BuildConfig.DISCORD_APPLICATION_ID.toLong())
            check(nativeHandle != 0L) { "Discord Social SDK client could not be created." }
            lastError = null
            callbackHandler.removeCallbacks(callbackPump)
            callbackHandler.post(callbackPump)
            true
        } catch (error: Throwable) {
            nativeHandle = 0L
            lastError = error.cause?.message ?: error.message ?: "Discord Social SDK initialization failed."
            false
        }
    }

    fun publish(
        details: String,
        state: String,
        sourceAppName: String,
        startTimestampSeconds: Long?,
        endTimestampSeconds: Long?,
        artworkUrl: String? = null,
        album: String = "",
        buttonUrl: String? = null,
        forcePlayingActivity: Boolean = false
    ): Boolean {
        val handle = nativeHandle
        if (handle == 0L) {
            lastError = "Discord Social SDK is not initialized."
            return false
        }
        return try {
            nativeUpdatePresence(
                handle,
                details.take(MAX_TEXT_LENGTH),
                state.take(MAX_TEXT_LENGTH),
                sourceAppName.take(MAX_TEXT_LENGTH),
                startTimestampSeconds ?: 0L,
                endTimestampSeconds ?: 0L,
                artworkUrl.orEmpty(),
                album.take(MAX_TEXT_LENGTH),
                buttonUrl.orEmpty(),
                forcePlayingActivity
            )
            lastError = null
            true
        } catch (error: Throwable) {
            lastError = error.message ?: "Unable to update Discord Rich Presence."
            false
        }
    }

    fun lastNativePresenceResult(): String? {
        if (nativeHandle == 0L) return null
        return runCatching { nativeGetLastPresenceResult() }.getOrNull()
    }

    fun clear() {
        val handle = nativeHandle
        if (handle != 0L) runCatching { nativeClearPresence(handle) }
    }

    override fun close() {
        callbackHandler.removeCallbacks(callbackPump)
        val handle = nativeHandle
        nativeHandle = 0L
        if (handle != 0L) {
            runCatching { nativeClearPresence(handle) }
            runCatching { nativeDestroy(handle) }
        }
    }

    private external fun nativeCreate(applicationId: Long): Long
    private external fun nativeUpdatePresence(
        handle: Long,
        details: String,
        state: String,
        sourceAppName: String,
        startTimestampSeconds: Long,
        endTimestampSeconds: Long,
        artworkUrl: String,
        album: String,
        buttonUrl: String,
        forcePlayingActivity: Boolean
    )
    private external fun nativeGetLastPresenceResult(): String
    private external fun nativeRunCallbacks(handle: Long)
    private external fun nativeClearPresence(handle: Long)
    private external fun nativeDestroy(handle: Long)

    private companion object {
        const val CALLBACK_INTERVAL_MS = 100L
        const val MAX_TEXT_LENGTH = 128
    }
}