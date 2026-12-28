import java.net.HttpURLConnection
import java.net.URL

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

// Bundle Space Grotesk from the upstream Google Fonts repository when building.
val downloadSpaceGroteskFont by tasks.registering {
    val fontFile = layout.projectDirectory.file("src/main/res/font/space_grotesk.ttf").asFile
    outputs.file(fontFile)
    doLast {
        if (!fontFile.isFile || fontFile.length() < 50_000L) {
            fontFile.parentFile.mkdirs()
            val connection = URL(
                "https://raw.githubusercontent.com/google/fonts/2861cb7b12f90c0a294a12ed666e381e2211872f/ofl/spacegrotesk/SpaceGrotesk%5Bwght%5D.ttf"
            ).openConnection() as HttpURLConnection
            connection.connectTimeout = 15_000
            connection.readTimeout = 30_000
            try {
                connection.inputStream.use { input ->
                    fontFile.outputStream().use { output -> input.copyTo(output) }
                }
            } finally {
                connection.disconnect()
            }
            check(fontFile.length() >= 50_000L) { "Space Grotesk font download was incomplete" }
        }
    }
}

tasks.named("preBuild").configure {
    dependsOn(downloadSpaceGroteskFont)
}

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
        buildConfigField("String", "APP_DISPLAY_NAME", "\"R.MusEnce\"")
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
            manifestPlaceholders["appLabel"] = "D.MusEnce"
            buildConfigField("String", "APP_DISPLAY_NAME", "\"D.MusEnce\"")
        }
        release {
            // Keep the production package ID identical to the last working release (#397).
            // Do not add a release suffix: Android and Discord must see ru.rbarty.ymusence.
            manifestPlaceholders["appLabel"] = "R.MusEnce"
            buildConfigField("String", "APP_DISPLAY_NAME", "\"R.MusEnce\"")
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
