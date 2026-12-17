#include <jni.h>
#include <android/log.h>

#include <cstdint>
#include <vector>
#include <chrono>
#include <sstream>
#include <thread>
#include <memory>
#include <mutex>
#include <optional>
#include <string>
#include <utility>

#define DISCORDPP_IMPLEMENTATION
#include <discordpp.h>

namespace {

std::mutex gClientMutex;
std::unique_ptr<discordpp::Client> gClient;
std::mutex gResultMutex;
std::string gLastPresenceResult = "No native Discord SDK response yet.";
std::uint64_t gLatestPresenceRequestId = 0;
std::uint64_t gNativeCallbackPumpCount = 0;
std::uint64_t gPresenceCallbackCount = 0;
std::uint64_t gStalePresenceCallbackCount = 0;
std::uint64_t gLastCallbackPumpAtMs = 0;
std::uint64_t gLastPresenceCallbackAtMs = 0;
std::uint64_t gLastPresenceRequestAtMs = 0;
std::string gLastCallbackThread = "unknown";
std::vector<std::string> gSdkLogLines;

std::uint64_t MonotonicNowMs() {
    return static_cast<std::uint64_t>(
        std::chrono::duration_cast<std::chrono::milliseconds>(
            std::chrono::steady_clock::now().time_since_epoch()
        ).count()
    );
}

std::string CurrentThreadId() {
    std::ostringstream stream;
    stream << std::this_thread::get_id();
    return stream.str();
}

void SetLastPresenceResult(const std::string& value) {
    std::lock_guard<std::mutex> lock(gResultMutex);
    gLastPresenceResult = value;
}

void SetPresenceCallbackResult(std::uint64_t requestId, const std::string& value) {
    std::lock_guard<std::mutex> lock(gResultMutex);
    ++gPresenceCallbackCount;
    gLastPresenceCallbackAtMs = MonotonicNowMs();
    gLastCallbackThread = CurrentThreadId();
    // A callback from a request superseded by a reconnect/restart must never
    // overwrite the result currently awaited by the Kotlin runtime.
    if (requestId != gLatestPresenceRequestId) {
        ++gStalePresenceCallbackCount;
        return;
    }
    gLastPresenceResult = value;
}

std::string ToUtf8(JNIEnv* env, jstring value) {
    if (value == nullptr) return {};
    const char* chars = env->GetStringUTFChars(value, nullptr);
    if (chars == nullptr) return {};
    std::string result(chars);
    env->ReleaseStringUTFChars(value, chars);
    return result;
}

discordpp::Client* GetClient(jlong handle) {
    auto* candidate = reinterpret_cast<discordpp::Client*>(handle);
    if (candidate == nullptr || gClient.get() != candidate) return nullptr;
    return candidate;
}

std::string TruncateUtf8(std::string value, std::size_t maxCodePoints) {
    std::size_t end = 0;
    std::size_t count = 0;
    while (end < value.size()) {
        const auto byte = static_cast<unsigned char>(value[end]);
        if ((byte & 0xC0) != 0x80) {
            if (count == maxCodePoints) break;
            ++count;
        }
        ++end;
    }
    value.resize(end);
    return value;
}

}  // namespace

extern "C" JNIEXPORT jlong JNICALL
Java_ru_rbarty_ymusence_presence_DiscordSocialSdkBridge_nativeCreate(
    JNIEnv*, jobject, jlong applicationId) {
    std::lock_guard<std::mutex> lock(gClientMutex);
    if (gClient) return reinterpret_cast<jlong>(gClient.get());

    auto client = std::make_unique<discordpp::Client>();
    client->SetApplicationId(static_cast<std::uint64_t>(applicationId));
    gClient = std::move(client);
    // Capture the SDK's own transport/RPC diagnostics. A successful
    // UpdateRichPresence callback only confirms SDK acceptance; these logs
    // help distinguish that from an RPC/session problem in the Discord app.
    gClient->AddLogCallback(
        [](std::string message, discordpp::LoggingSeverity severity) {
            std::lock_guard<std::mutex> resultLock(gResultMutex);
            std::string line = "severity=" +
                std::to_string(static_cast<int>(severity)) + ": " +
                message;
            if (line.size() > 600) line.resize(600);
            gSdkLogLines.push_back(std::move(line));
            if (gSdkLogLines.size() > 30) gSdkLogLines.erase(gSdkLogLines.begin());
        },
        discordpp::LoggingSeverity::Info
    );
    return reinterpret_cast<jlong>(gClient.get());
}

extern "C" JNIEXPORT void JNICALL
Java_ru_rbarty_ymusence_presence_DiscordSocialSdkBridge_nativeUpdatePresence(
    JNIEnv* env,
    jobject,
    jlong handle,
    jstring details,
    jstring state,
    jstring sourceAppName,
    jlong startTimestampSeconds,
    jlong endTimestampSeconds,
    jstring artworkUrl,
    jstring album,
    jstring buttonUrl,
    jboolean forcePlayingActivity,
    jboolean includeSupportedPlatforms,
    jlong requestId) {
    std::lock_guard<std::mutex> lock(gClientMutex);
    discordpp::Client* client = GetClient(handle);
    if (client == nullptr) return;

    const std::string detailsText = ToUtf8(env, details);
    const std::string stateText = ToUtf8(env, state);
    const std::string sourceAppNameText = ToUtf8(env, sourceAppName);

    discordpp::Activity activity{};
    activity.SetType(forcePlayingActivity == JNI_TRUE
        ? discordpp::ActivityTypes::Playing
        : discordpp::ActivityTypes::Listening);
    activity.SetName(sourceAppNameText.empty() ? "Music" : sourceAppNameText);
    // Discord Android requires explicit platform metadata for mobile Rich Presence.
    if (includeSupportedPlatforms == JNI_TRUE) {
        activity.SetSupportedPlatforms(discordpp::ActivityGamePlatforms::Android);
    }
    const std::string artworkUrlText = ToUtf8(env, artworkUrl);
    const std::string albumText = ToUtf8(env, album);
    const std::string buttonUrlText = ToUtf8(env, buttonUrl);
    if (!detailsText.empty()) activity.SetDetails(detailsText);
    if (!stateText.empty()) activity.SetState(stateText);

    if (startTimestampSeconds > 0 || endTimestampSeconds > 0) {
        discordpp::ActivityTimestamps timestamps{};
        if (startTimestampSeconds > 0) {
            timestamps.SetStart(static_cast<std::uint64_t>(startTimestampSeconds));
        }
        if (endTimestampSeconds > 0) {
            timestamps.SetEnd(static_cast<std::uint64_t>(endTimestampSeconds));
        }
        activity.SetTimestamps(std::move(timestamps));
    }

    // Allow artwork and album text to be tested independently. Discord's
    // asset object can carry a tooltip even when no large image is supplied.
    if (artworkUrlText.rfind("https://", 0) == 0 || !albumText.empty()) {
        discordpp::ActivityAssets assets{};
        if (artworkUrlText.rfind("https://", 0) == 0) {
            assets.SetLargeImage(artworkUrlText);
        }
        if (!albumText.empty()) {
            assets.SetLargeText(albumText);
        }
        activity.SetAssets(std::move(assets));
    }

    int localButtonCount = 0;
    if (buttonUrlText.rfind("https://", 0) == 0) {
        // Keep the Spotify-style action label aligned with the actual source app.
        // Discord button labels are limited; truncate on a UTF-8 code-point boundary.
        discordpp::ActivityButton button{};
        const std::string buttonLabel = TruncateUtf8(
            "Open in " + (sourceAppNameText.empty() ? std::string("Music") : sourceAppNameText),
            32
        );
        button.SetLabel(buttonLabel);
        button.SetUrl(buttonUrlText);
        activity.AddButton(std::move(button));
        localButtonCount = 1;
    }

    {
        std::lock_guard<std::mutex> resultLock(gResultMutex);
        gLatestPresenceRequestId = static_cast<std::uint64_t>(requestId);
        gLastPresenceRequestAtMs = MonotonicNowMs();
        gLastPresenceResult = "PENDING:" + std::to_string(requestId) + ":waiting for Discord Social SDK callback";
    }
    client->UpdateRichPresence(std::move(activity), [localButtonCount, requestId](discordpp::ClientResult result) {
        if (result.Successful()) {
            SetPresenceCallbackResult(static_cast<std::uint64_t>(requestId), "SUCCESS:" + std::to_string(requestId) + ":Discord Social SDK accepted the Rich Presence update; localButtonCount=" + std::to_string(localButtonCount));
            __android_log_print(ANDROID_LOG_INFO, "YMusenceDiscord", "Rich Presence update accepted by Discord SDK.");
        } else {
            const std::string errorText = result.ToString();
            SetPresenceCallbackResult(
                static_cast<std::uint64_t>(requestId),
                "FAILED:" + std::to_string(requestId) + ":type=" + std::to_string(static_cast<int>(result.Type())) +
                "; code=" + std::to_string(result.ErrorCode()) +
                "; retryable=" + (result.Retryable() ? "true" : "false") +
                "; message=" + errorText
            );
            __android_log_print(
                ANDROID_LOG_ERROR,
                "YMusenceDiscord",
                "Rich Presence update failed: type=%d, code=%d, retryable=%s, message=%s",
                static_cast<int>(result.Type()),
                result.ErrorCode(),
                result.Retryable() ? "true" : "false",
                errorText.c_str()
            );
        }
    });
}

extern "C" JNIEXPORT void JNICALL
Java_ru_rbarty_ymusence_presence_DiscordSocialSdkBridge_nativeTestMinimalPresence(
    JNIEnv*, jobject, jlong handle, jlong requestId) {
    std::lock_guard<std::mutex> lock(gClientMutex);
    discordpp::Client* client = GetClient(handle);
    if (client == nullptr) return;

    // Canonical minimal payload from Discord's unauthenticated RPC guide:
    // Playing + details + state, with no optional metadata.
    discordpp::Activity activity{};
    activity.SetType(discordpp::ActivityTypes::Playing);
    activity.SetDetails("R.MusEnce RPC test");
    activity.SetState("Android RPC transport check");

    {
        std::lock_guard<std::mutex> resultLock(gResultMutex);
        gLatestPresenceRequestId = static_cast<std::uint64_t>(requestId);
        gLastPresenceRequestAtMs = MonotonicNowMs();
        gLastPresenceResult = "PENDING:" + std::to_string(requestId) +
            ":waiting for minimal Android RPC smoke-test callback";
    }

    client->UpdateRichPresence(std::move(activity), [requestId](discordpp::ClientResult result) {
        if (result.Successful()) {
            SetPresenceCallbackResult(
                static_cast<std::uint64_t>(requestId),
                "SUCCESS:" + std::to_string(requestId) +
                    ":minimal Android RPC smoke test accepted"
            );
            __android_log_print(
                ANDROID_LOG_INFO, "YMusenceDiscord",
                "Minimal Android RPC smoke test accepted by Discord SDK."
            );
        } else {
            const std::string errorText = result.ToString();
            SetPresenceCallbackResult(
                static_cast<std::uint64_t>(requestId),
                "FAILED:" + std::to_string(requestId) +
                    ":type=" + std::to_string(static_cast<int>(result.Type())) +
                    "; code=" + std::to_string(result.ErrorCode()) +
                    "; retryable=" + (result.Retryable() ? "true" : "false") +
                    "; message=" + errorText
            );
            __android_log_print(
                ANDROID_LOG_ERROR, "YMusenceDiscord",
                "Minimal Android RPC smoke test failed: %s", errorText.c_str()
            );
        }
    });
}

extern "C" JNIEXPORT void JNICALL
Java_ru_rbarty_ymusence_presence_DiscordSocialSdkBridge_nativeTestSourceNamePresence(
    JNIEnv* env, jobject, jlong handle, jstring details, jstring state,
    jstring sourceAppName, jlong requestId) {
    std::lock_guard<std::mutex> lock(gClientMutex);
    discordpp::Client* client = GetClient(handle);
    if (client == nullptr) return;

    discordpp::Activity activity{};
    activity.SetType(discordpp::ActivityTypes::Playing);
    const std::string appName = ToUtf8(env, sourceAppName);
    activity.SetName(appName.empty() ? "Music" : appName);
    const std::string detailsText = ToUtf8(env, details);
    const std::string stateText = ToUtf8(env, state);
    if (!detailsText.empty()) activity.SetDetails(detailsText);
    if (!stateText.empty()) activity.SetState(stateText);

    {
        std::lock_guard<std::mutex> resultLock(gResultMutex);
        gLatestPresenceRequestId = static_cast<std::uint64_t>(requestId);
        gLastPresenceRequestAtMs = MonotonicNowMs();
        gLastPresenceResult = "PENDING:" + std::to_string(requestId) +
            ":waiting for source-name-only RPC callback";
    }
    client->UpdateRichPresence(std::move(activity), [requestId](discordpp::ClientResult result) {
        if (result.Successful()) {
            SetPresenceCallbackResult(static_cast<std::uint64_t>(requestId),
                "SUCCESS:" + std::to_string(requestId) + ":source-name-only activity accepted");
        } else {
            const std::string errorText = result.ToString();
            SetPresenceCallbackResult(static_cast<std::uint64_t>(requestId),
                "FAILED:" + std::to_string(requestId) + ":type=" +
                std::to_string(static_cast<int>(result.Type())) + "; code=" +
                std::to_string(result.ErrorCode()) + "; retryable=" +
                (result.Retryable() ? "true" : "false") + "; message=" + errorText);
        }
    });
}

extern "C" JNIEXPORT jstring JNICALL
Java_ru_rbarty_ymusence_presence_DiscordSocialSdkBridge_nativeGetLastPresenceResult(
    JNIEnv* env, jobject) {
    std::lock_guard<std::mutex> lock(gResultMutex);
    return env->NewStringUTF(gLastPresenceResult.c_str());
}

extern "C" JNIEXPORT jstring JNICALL
Java_ru_rbarty_ymusence_presence_DiscordSocialSdkBridge_nativeGetDiagnostics(
    JNIEnv* env, jobject) {
    std::lock_guard<std::mutex> lock(gResultMutex);
    const std::uint64_t now = MonotonicNowMs();
    const auto age = [now](std::uint64_t timestamp) -> std::string {
        return timestamp == 0 ? "never" : std::to_string(now - timestamp);
    };
    std::string report =
        "native_callback_pump_count=" + std::to_string(gNativeCallbackPumpCount) +
        "; last_callback_pump_age_ms=" + age(gLastCallbackPumpAtMs) +
        "; presence_callback_count=" + std::to_string(gPresenceCallbackCount) +
        "; stale_presence_callback_count=" + std::to_string(gStalePresenceCallbackCount) +
        "; last_presence_callback_age_ms=" + age(gLastPresenceCallbackAtMs) +
        "; last_presence_request_age_ms=" + age(gLastPresenceRequestAtMs) +
        "; latest_request_id=" + std::to_string(gLatestPresenceRequestId) +
        "; last_callback_thread=" + gLastCallbackThread;
    for (const auto& line : gSdkLogLines) {
        report += "\\n" + line;
    }
    return env->NewStringUTF(report.c_str());
}

extern "C" JNIEXPORT void JNICALL
Java_ru_rbarty_ymusence_presence_DiscordSocialSdkBridge_nativeRunCallbacks(
    JNIEnv*, jobject, jlong handle) {
    std::lock_guard<std::mutex> lock(gClientMutex);
    if (GetClient(handle) != nullptr) {
        discordpp::RunCallbacks();
        std::lock_guard<std::mutex> resultLock(gResultMutex);
        ++gNativeCallbackPumpCount;
        gLastCallbackPumpAtMs = MonotonicNowMs();
        gLastCallbackThread = CurrentThreadId();
    }
}

extern "C" JNIEXPORT void JNICALL
Java_ru_rbarty_ymusence_presence_DiscordSocialSdkBridge_nativeClearPresence(
    JNIEnv*, jobject, jlong handle) {
    std::lock_guard<std::mutex> lock(gClientMutex);
    if (discordpp::Client* client = GetClient(handle)) client->ClearRichPresence();
}

extern "C" JNIEXPORT void JNICALL
Java_ru_rbarty_ymusence_presence_DiscordSocialSdkBridge_nativeDestroy(
    JNIEnv*, jobject, jlong handle) {
    std::lock_guard<std::mutex> lock(gClientMutex);
    if (discordpp::Client* client = GetClient(handle)) {
        // Explicitly clear before releasing the RPC client. This is best-effort:
        // Android force-stop/uninstall can terminate the process before JNI runs.
        client->ClearRichPresence();
        discordpp::RunCallbacks();
        gClient.reset();
    }
}
