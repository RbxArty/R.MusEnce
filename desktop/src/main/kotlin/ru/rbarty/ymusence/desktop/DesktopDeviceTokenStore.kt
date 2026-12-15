package ru.rbarty.ymusence.desktop

import java.util.prefs.Preferences
import java.util.concurrent.TimeUnit

/**
 * Stores a desktop sync token using the OS credential store:
 * Windows DPAPI (current user) or Linux Secret Service via secret-tool.
 * No plaintext token is written to a preferences file.
 */
object DesktopDeviceTokenStore {
    private val preferences = Preferences.userNodeForPackage(DesktopDeviceTokenStore::class.java)
    private const val WINDOWS_BLOB_KEY = "windows_dpapi_sync_token"

    fun load(): String? {
        return when (currentPlatform()) {
            Platform.WINDOWS -> {
                val encrypted = preferences.get(WINDOWS_BLOB_KEY, null) ?: return null
                runCommand(
                    listOf("powershell.exe", "-NoProfile", "-NonInteractive", "-Command", WINDOWS_DECRYPT),
                    encrypted
                ).trim().takeIf { it.matches(Regex("^[A-Fa-f0-9]{64}$")) }
            }
            Platform.LINUX -> runCatching {
                runCommand(
                    listOf("secret-tool", "lookup", "application", "rmusence", "key", "device-token"),
                    ""
                ).trim().takeIf { it.matches(Regex("^[A-Fa-f0-9]{64}$")) }
            }.getOrNull()
            Platform.OTHER -> null
        }
    }

    fun save(token: String) {
        require(token.matches(Regex("^[A-Fa-f0-9]{64}$")))
        when (currentPlatform()) {
            Platform.WINDOWS -> {
                val encrypted = runCommand(
                    listOf("powershell.exe", "-NoProfile", "-NonInteractive", "-Command", WINDOWS_ENCRYPT),
                    token
                ).trim()
                require(encrypted.isNotBlank()) { "Windows credential encryption returned no data." }
                preferences.put(WINDOWS_BLOB_KEY, encrypted)
            }
            Platform.LINUX -> runCommand(
                listOf(
                    "secret-tool", "store", "--label=R.MusEnce device sync",
                    "application", "rmusence", "key", "device-token"
                ),
                token
            )
            Platform.OTHER -> error("Secure device-token storage is not supported on this platform.")
        }
    }

    fun clear() {
        when (currentPlatform()) {
            Platform.WINDOWS -> preferences.remove(WINDOWS_BLOB_KEY)
            Platform.LINUX -> runCatching {
                runCommand(
                    listOf("secret-tool", "clear", "application", "rmusence", "key", "device-token"),
                    ""
                )
            }
            Platform.OTHER -> Unit
        }
    }

    private enum class Platform { WINDOWS, LINUX, OTHER }

    private fun currentPlatform(): Platform {
        val os = System.getProperty("os.name").lowercase()
        return when {
            os.contains("win") -> Platform.WINDOWS
            os.contains("linux") -> Platform.LINUX
            else -> Platform.OTHER
        }
    }

    private fun runCommand(command: List<String>, input: String): String {
        val process = ProcessBuilder(command).start()
        process.outputStream.bufferedWriter().use { it.write(input) }
        if (!process.waitFor(12, TimeUnit.SECONDS)) {
            process.destroyForcibly()
            error("Secure storage command timed out.")
        }
        val stdout = process.inputStream.bufferedReader().use { it.readText() }
        val stderr = process.errorStream.bufferedReader().use { it.readText() }
        check(process.exitValue() == 0) {
            stderr.trim().ifBlank { "Secure storage command failed (\${process.exitValue()})." }
        }
        return stdout
    }

    private const val WINDOWS_ENCRYPT = """
        ${'
        ${'
        ConvertFrom-SecureString ${'
    """

    private const val WINDOWS_DECRYPT = """
        ${'
        ${'
        ${'
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR(${'
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR(${'
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR(${'
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR(${'
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR(${'
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR(${'
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}secure = ConvertTo-SecureString ${'
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
}plain = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $plain -AsPlainText -Force
        ConvertFrom-SecureString $secure
    """

    private const val WINDOWS_DECRYPT = """
        $encrypted = [Console]::In.ReadToEnd()
        $secure = ConvertTo-SecureString $encrypted
        $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
        try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
    """
}
