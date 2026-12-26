import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.compose.multiplatform)
}

dependencies {
    implementation(project(":shared"))
    implementation(libs.gson)
    implementation(compose.desktop.currentOs)
    implementation(compose.material3)
}

kotlin {
    jvmToolchain(17)
}

compose.desktop {
    application {
        mainClass = "ru.rbarty.ymusence.desktop.MainKt"
        jvmArgs += "-Drmusence.version=Beta v0.12.${providers.gradleProperty("appVersionCode").orElse("0").get()}"
        nativeDistributions {
            targetFormats(TargetFormat.Msi, TargetFormat.Deb)
            packageName = "R.MusEnce"
            packageVersion = "0.12.${providers.gradleProperty("appVersionCode").orElse("0").get()}"
            description = "R.MusEnce — Discord Rich Presence and music activity"
            vendor = "RbxArty"
        }
    }
}
