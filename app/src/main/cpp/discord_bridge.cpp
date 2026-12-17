#include <jni.h>
#include <android/log.h>

#include <cstdint>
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

void SetLastPresenceResult(const std::string& value) {
    std::lock_guard<std::mutex> lock(gResultMutex);
    gLastPresenceResult = value;
}

void SetPresenceCallbackResult(std::uint64_t requestId, const std::string& value) {
    std::lock_guard<std::mutex> lock(gResultMutex);
    // A callback from a request superseded by a reconnect/restart must never
    // overwrite the result currently awaited by the Kotlin runtime.
    if (requestId != gLatestPresenceRequestId) return;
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
    // This client runs on Android. Discord requires supported-platform metadata
    // for mobile Rich Presence to be surfaced by the signed-in Android client.
    activity.SetSupportedPlatforms(discordpp::ActivityGamePlatforms::Android);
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

    if (artworkUrlText.rfind("https://", 0) == 0) {
        discordpp::ActivityAssets assets{};
        assets.SetLargeImage(artworkUrlText);
        if (!albumText.empty()) assets.SetLargeText(albumText);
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

extern "C" JNIEXPORT jstring JNICALL
Java_ru_rbarty_ymusence_presence_DiscordSocialSdkBridge_nativeGetLastPresenceResult(
    JNIEnv* env, jobject) {
    std::lock_guard<std::mutex> lock(gResultMutex);
    return env->NewStringUTF(gLastPresenceResult.c_str());
}

extern "C" JNIEXPORT void JNICALL
Java_ru_rbarty_ymusence_presence_DiscordSocialSdkBridge_nativeRunCallbacks(
    JNIEnv*, jobject, jlong handle) {
    std::lock_guard<std::mutex> lock(gClientMutex);
    if (GetClient(handle) != nullptr) discordpp::RunCallbacks();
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
