package ru.rbarty.ymusence.presence

import android.app.Activity
import android.os.Handler
import android.os.Looper
import ru.rbarty.ymusence.BuildConfig

/**
 * Thin Android adapter for Discord Social SDK's unauthenticated Rich Presence RPC.
 *
 * The official AAR is intentionally supplied as a local, non-committed dependency:
 * app/libs/discord_partner_sdk.aar
 */
class DiscordSocialSdkBridge(private var activity: Activity) : AutoCloseable {
    @Volatile private var nativeHandle: Long = 0L
    @Volatile var lastError: String? = null
        private set
    private var callbackPumpFailureReported = false

    // Keep the SDK callback pump on Android's main looper, matching the
    // already-tested integration thread until the private SDK's threading
    // guarantees can be verified against its complete package.
    private val callbackHandler = Handler(Looper.getMainLooper())
    private val callbackPump = object : Runnable {
        override fun run() {
            val handle = nativeHandle
            if (handle != 0L) {
                val callbackResult = runCatching { nativeRunCallbacks(handle) }
                callbackResult.onSuccess {
                    callbackPumpFailureReported = false
                }.onFailure { error ->
                    lastError = error.message ?: "Discord SDK callback pump failed."
                    if (!callbackPumpFailureReported) {
                        callbackPumpFailureReported = true
                        PresenceDiagnostics.record("Discord SDK callback pump failed: ${error.javaClass.simpleName}")
                    }
                }
                callbackHandler.postDelayed(this, CALLBACK_INTERVAL_MS)
            }
        }
    }

    val isAvailable: Boolean
        get() = BuildConfig.DISCORD_SOCIAL_SDK_AVAILABLE

    val isInitialized: Boolean
        get() = nativeHandle != 0L

    /**
     * The process-wide runtime can outlive a recreated Activity. Keep the SDK's
     * engine Activity current so a later network-triggered SDK restart never
     * reattaches a destroyed Activity.
     */
    fun updateActivity(newActivity: Activity): Boolean {
        if (activity === newActivity) return true
        activity = newActivity
        if (!isAvailable) return false
        return runCatching {
            val sdkInit = Class.forName("com.discord.socialsdk.DiscordSocialSdkInit")
            sdkInit.getMethod("setEngineActivity", Activity::class.java)
                .invoke(null, newActivity)
            true
        }.getOrElse { error ->
            lastError = error.cause?.message ?: error.message
                ?: "Unable to update Discord SDK host Activity."
            PresenceDiagnostics.record("Discord SDK Activity rebind failed: ${error.javaClass.simpleName}")
            false
        }
    }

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
        forcePlayingActivity: Boolean = false,
        includeSupportedPlatforms: Boolean = true,
        requestId: Long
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
                forcePlayingActivity,
                includeSupportedPlatforms,
                requestId
            )
            lastError = null
            true
        } catch (error: Throwable) {
            lastError = error.message ?: "Unable to update Discord Rich Presence."
            false
        }
    }

    /**
     * Sends the smallest documented Android RPC activity. This deliberately
     * excludes app-name overrides, platform flags, timestamps, assets and buttons
     * so diagnostics can separate transport failures from payload-field issues.
     */
    fun testMinimalPresence(requestId: Long): Boolean {
        val handle = nativeHandle
        if (handle == 0L) {
            lastError = "Discord Social SDK is not initialized."
            return false
        }
        return try {
            nativeTestMinimalPresence(handle, requestId)
            lastError = null
            true
        } catch (error: Throwable) {
            lastError = error.message ?: "Unable to send minimal Discord RPC test."
            false
        }
    }

    /** Tests app-name override with only Playing + name + details/state. */
    fun testSourceNamePresence(details: String, state: String, sourceAppName: String, requestId: Long): Boolean {
        val handle = nativeHandle
        if (handle == 0L) {
            lastError = "Discord Social SDK is not initialized."
            return false
        }
        return try {
            nativeTestSourceNamePresence(
                handle, details.take(MAX_TEXT_LENGTH), state.take(MAX_TEXT_LENGTH),
                sourceAppName.take(MAX_TEXT_LENGTH), requestId
            )
            lastError = null
            true
        } catch (error: Throwable) {
            lastError = error.message ?: "Unable to send source-name diagnostic."
            false
        }
    }

    fun lastNativePresenceResult(): String? {
        if (nativeHandle == 0L) return null
        return runCatching { nativeGetLastPresenceResult() }.getOrNull()
    }

    fun nativeDiagnostics(): String {
        if (nativeHandle == 0L) return "native_diagnostics=unavailable; reason=client_not_initialized"
        return runCatching { nativeGetDiagnostics() }
            .getOrElse { "native_diagnostics_failed=" + it.javaClass.simpleName }
    }

    fun restart(): Boolean {
        close()
        return initialize()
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
            // nativeDestroy() performs the single best-effort clear and pumps
            // the SDK callbacks before releasing the native client. Clearing
            // here as well submits two consecutive clear operations during
            // timeout recovery and can race the immediately following client
            // initialization.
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
        forcePlayingActivity: Boolean,
        includeSupportedPlatforms: Boolean,
        requestId: Long
    )
    private external fun nativeTestMinimalPresence(handle: Long, requestId: Long)
    private external fun nativeTestSourceNamePresence(handle: Long, details: String, state: String, sourceAppName: String, requestId: Long)
    private external fun nativeGetLastPresenceResult(): String
    private external fun nativeGetDiagnostics(): String
    private external fun nativeRunCallbacks(handle: Long)
    private external fun nativeClearPresence(handle: Long)
    private external fun nativeDestroy(handle: Long)

    private companion object {
        const val CALLBACK_INTERVAL_MS = 100L
        const val MAX_TEXT_LENGTH = 128
    }
}
