package ru.rbarty.ymusence.desktop

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.net.StandardProtocolFamily
import java.net.UnixDomainSocketAddress
import java.nio.channels.Channels
import java.nio.channels.SocketChannel
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import ru.rbarty.ymusence.shared.PresencePayload

/** Discord's documented local IPC transport. No Discord token or OAuth flow is used. */
class DiscordIpcClient : AutoCloseable {
    private var socket: SocketChannel? = null
    private var pipeFile: RandomAccessFile? = null
    private var input: DataInputStream? = null
    private var output: DataOutputStream? = null

    @Synchronized
    fun connect(applicationId: String): String {
        require(applicationId.matches(Regex("[0-9]{17,20}"))) {
            "Enter a valid Discord Application ID (17–20 digits)."
        }
        closeTransport()
        var lastError: Exception? = null
        for (candidate in ipcCandidates()) {
            try {
                open(candidate)
                sendFrame(0, """{"v":1,"client_id":"$applicationId"}""")
                val ready = readFrame()
                if (ready.first != 1 || !ready.second.contains("\"READY\"")) {
                    throw IllegalStateException("Discord did not send a READY response.")
                }
                return "Connected to Discord."
            } catch (error: Exception) {
                lastError = error
                closeTransport()
            }
        }
        throw IllegalStateException(lastError?.message ?: "Discord desktop was not found. Open Discord and try again.")
    }

    @Synchronized
    fun publish(payload: PresencePayload) {
        check(input != null && output != null) { "Connect to Discord first." }
        val artworkUrl = payload.artworkUrl
        val buttonUrl = payload.buttonUrl
        val activity = buildString {
            append("{\"type\":2,\"name\":\"")
                .append(jsonEscape(payload.sourceAppName.take(128))).append("\"")
            if (payload.details.isNotBlank()) {
                append(",\"details\":\"").append(jsonEscape(payload.details.take(128))).append("\"")
            }
            if (payload.state.isNotBlank()) {
                append(",\"state\":\"").append(jsonEscape(payload.state.take(128))).append("\"")
            }
            if (payload.startTimestampSeconds != null || payload.endTimestampSeconds != null) {
                append(",\"timestamps\":{")
                val fields = mutableListOf<String>()
                payload.startTimestampSeconds?.let { fields += "\"start\":$it" }
                payload.endTimestampSeconds?.let { fields += "\"end\":$it" }
                append(fields.joinToString(",")).append("}")
            }
            artworkUrl?.let { imageUrl ->
                append(",\"assets\":{\"large_image\":\"")
                    .append(jsonEscape(imageUrl)).append("\"")
                if (payload.album.isNotBlank()) {
                    append(",\"large_text\":\"").append(jsonEscape(payload.album)).append("\"")
                }
                append("}")
            }
            buttonUrl?.let { trackUrl ->
                append(",\"buttons\":[{\"label\":\"")
                    .append(jsonEscape(("Listen on " + payload.sourceAppName).take(32)))
                    .append("\",\"url\":\"").append(jsonEscape(trackUrl)).append("\"}]")
            }
            append("}")
        }
        val pid = ProcessHandle.current().pid()
        val message = "{\"cmd\":\"SET_ACTIVITY\",\"args\":{\"pid\":" + pid +
            ",\"activity\":" + activity + "},\"nonce\":\"" + System.nanoTime() + "\"}"
        sendFrame(1, message)
        val response = readFrame()
        if (response.first != 1 || response.second.contains("\"evt\":\"ERROR\"")) {
            throw IllegalStateException("Discord rejected the Rich Presence update: " + response.second.take(240))
        }
    }

    @Synchronized
    fun clearActivity() {
        check(input != null && output != null) { "Connect to Discord first." }
        val pid = ProcessHandle.current().pid()
        val payload = "{\"cmd\":\"SET_ACTIVITY\",\"args\":{\"pid\":" + pid +
            ",\"activity\":null},\"nonce\":\"" + System.nanoTime() + "\"}"
        sendFrame(1, payload)
        val response = readFrame()
        if (response.first != 1 || response.second.contains("\"evt\":\"ERROR\"")) {
            throw IllegalStateException("Discord rejected the activity clear request.")
        }
    }
    @Synchronized
    fun publish(details: String, state: String) {
        check(input != null && output != null) { "Connect to Discord first." }
        val activity = buildString {
            append("{\"type\":2")
            if (details.isNotBlank()) append(",\"details\":\"").append(jsonEscape(details.take(128))).append("\"")
            if (state.isNotBlank()) append(",\"state\":\"").append(jsonEscape(state.take(128))).append("\"")
            append("}")
        }
        val pid = ProcessHandle.current().pid()
        val payload = "{\"cmd\":\"SET_ACTIVITY\",\"args\":{\"pid\":" + pid +
            ",\"activity\":" + activity + "},\"nonce\":\"" + System.nanoTime() + "\"}"
        sendFrame(1, payload)
        val response = readFrame()
        if (response.first != 1 || response.second.contains("\"evt\":\"ERROR\"")) {
            throw IllegalStateException("Discord rejected the Rich Presence update: " + response.second.take(240))
        }
    }

    @Synchronized
    override fun close() {
        try {
            if (input != null && output != null) {
                val pid = ProcessHandle.current().pid()
                val payload = "{\"cmd\":\"SET_ACTIVITY\",\"args\":{\"pid\":" + pid +
                    ",\"activity\":null},\"nonce\":\"" + System.nanoTime() + "\"}"
                sendFrame(1, payload)
            }
        } catch (_: Exception) {
        } finally {
            closeTransport()
        }
    }

    private fun open(path: String) {
        if (System.getProperty("os.name").startsWith("Windows", ignoreCase = true)) {
            val file = RandomAccessFile(path, "rw")
            pipeFile = file
            input = DataInputStream(FileInputStream(file.fd))
            output = DataOutputStream(FileOutputStream(file.fd))
        } else {
            val channel = SocketChannel.open(StandardProtocolFamily.UNIX)
            channel.connect(UnixDomainSocketAddress.of(Paths.get(path)))
            socket = channel
            input = DataInputStream(Channels.newInputStream(channel))
            output = DataOutputStream(Channels.newOutputStream(channel))
        }
    }

    private fun sendFrame(opcode: Int, json: String) {
        val bytes = json.toByteArray(Charsets.UTF_8)
        val stream = output ?: error("Discord IPC is not connected.")
        stream.writeInt(Integer.reverseBytes(opcode))
        stream.writeInt(Integer.reverseBytes(bytes.size))
        stream.write(bytes)
        stream.flush()
    }

    private fun readFrame(): Pair<Int, String> {
        val stream = input ?: error("Discord IPC is not connected.")
        val opcode = Integer.reverseBytes(stream.readInt())
        val length = Integer.reverseBytes(stream.readInt())
        require(length in 0..1_048_576) { "Invalid Discord IPC frame length." }
        val bytes = ByteArray(length)
        stream.readFully(bytes)
        return opcode to bytes.toString(Charsets.UTF_8)
    }

    private fun ipcCandidates(): List<String> {
        if (System.getProperty("os.name").startsWith("Windows", ignoreCase = true)) {
            return (0..9).map { "\\\\?\\pipe\\discord-ipc-$it" }
        }
        val prefixes = listOf("XDG_RUNTIME_DIR", "TMPDIR", "TMP", "TEMP")
            .mapNotNull { System.getenv(it)?.takeIf(String::isNotBlank) }
            .distinct()
        return (prefixes + "/tmp").distinct().flatMap { directory ->
            (0..9).map { "$directory/discord-ipc-$it" }
        }.filter { Files.exists(Path.of(it)) }
    }

    private fun jsonEscape(value: String): String = buildString {
        value.forEach { char ->
            when (char) {
                '\\' -> append("\\\\")
                '"' -> append("\\\"")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> if (char.code < 0x20) append(' ') else append(char)
            }
        }
    }

    private fun closeTransport() {
        try { input?.close() } catch (_: Exception) {}
        try { output?.close() } catch (_: Exception) {}
        try { socket?.close() } catch (_: Exception) {}
        try { pipeFile?.close() } catch (_: Exception) {}
        input = null
        output = null
        socket = null
        pipeFile = null
    }
}
