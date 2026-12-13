plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

val discordSocialSdkAar = file("libs/discord_partner_sdk.aar")
val hasDiscordSocialSdk = discordSocialSdkAar.isFile
android {
    namespace = "ru.rbarty.ymusence"
    compileSdk = 36
    defaultConfig {
        applicationId = "ru.rbarty.ymusence"
        minSdk = 34
        targetSdk = 36
        versionCode = providers.gradleProperty("appVersionCode").orElse("1").get().toInt()
        versionName = providers.gradleProperty("appVersionName").orElse("1").get()
        // Public Discord application identifier; not a user credential.
        buildConfigField("String", "DISCORD_APPLICATION_ID", "\"1581426478522966089\"")
        buildConfigField("boolean", "DISCORD_SOCIAL_SDK_AVAILABLE", hasDiscordSocialSdk.toString())
        if (hasDiscordSocialSdk) {
            externalNativeBuild {
                cmake { cppFlags += "-std=c++20" }
            }
        }
    }
    buildFeatures {
        compose = true
        buildConfig = true
        prefab = hasDiscordSocialSdk
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    if (hasDiscordSocialSdk) {
        externalNativeBuild {
            cmake {
                path = file("src/main/cpp/CMakeLists.txt")
                version = "3.22.1"
            }
        }
    }
}
dependencies {
    if (hasDiscordSocialSdk) implementation(files(discordSocialSdkAar))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    debugImplementation(libs.androidx.compose.ui.tooling)
    testImplementation(libs.junit)
}
