plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

val discordSocialSdkAar = file("libs/discord_partner_sdk.aar")
val hasDiscordSocialSdk = discordSocialSdkAar.isFile
val hasReleaseSigning = listOf(
    "RELEASE_KEYSTORE_PATH",
    "RELEASE_KEYSTORE_PASSWORD",
    "RELEASE_KEY_ALIAS",
    "RELEASE_KEY_PASSWORD"
).all { !System.getenv(it).isNullOrBlank() }

android {
    namespace = "ru.rbarty.ymusence"
    compileSdk = 36

    defaultConfig {
        applicationId = "rmusence.app"
        minSdk = 34
        targetSdk = 36
        versionCode = providers.gradleProperty("appVersionCode").orElse("1").get().toInt()
        versionName = providers.gradleProperty("appVersionName").orElse("1").get()
        // Public Discord application identifier; not a user credential.
        buildConfigField("String", "DISCORD_APPLICATION_ID", "\"1581426478522966089\"")
        buildConfigField("boolean", "DISCORD_SOCIAL_SDK_AVAILABLE", hasDiscordSocialSdk.toString())
        // Keep RPC identity and app label identical in Debug and Release.
        buildConfigField("String", "APP_DISPLAY_NAME", "\"R.MusEnce\"")
        resValue("string", "app_name", "R.MusEnce")
        if (hasDiscordSocialSdk) {
            externalNativeBuild {
                cmake { cppFlags += "-std=c++20" }
            }
        }
    }

    signingConfigs {
        create("release") {
            storeFile = file(System.getenv("RELEASE_KEYSTORE_PATH") ?: "release-keystore.jks")
            storePassword = System.getenv("RELEASE_KEYSTORE_PASSWORD") ?: ""
            keyAlias = System.getenv("RELEASE_KEY_ALIAS") ?: "rmusence"
            keyPassword = System.getenv("RELEASE_KEY_PASSWORD") ?: ""
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
            buildConfigField("String", "APP_DISPLAY_NAME", "\\"D.MusEnce\\"")
            resValue("string", "app_name", "D.MusEnce")
        }
        release {
            buildConfigField("String", "APP_DISPLAY_NAME", "\\"R.MusEnce\\"")
            resValue("string", "app_name", "R.MusEnce")
            // Use the production key when configured; otherwise keep CI release APKs
            // installable with the standard debug key for tester builds.
            signingConfig = if (hasReleaseSigning) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("debug")
            }
            isMinifyEnabled = false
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
    implementation(project(":shared"))
    implementation(libs.gson)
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
