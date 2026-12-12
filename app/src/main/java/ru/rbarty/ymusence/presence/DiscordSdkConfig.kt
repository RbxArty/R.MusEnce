package ru.rbarty.ymusence.presence

import ru.rbarty.ymusence.BuildConfig

/**
 * Public configuration for the Y.MusEnce Discord application.
 *
 * The Application ID identifies this app in Discord. It is not a user token,
 * client secret, or personal Discord account identifier.
 */
object DiscordSdkConfig {
    const val APPLICATION_ID: String = BuildConfig.DISCORD_APPLICATION_ID

    val isConfigured: Boolean
        get() = APPLICATION_ID.matches(Regex("[0-9]{17,20}"))
}
