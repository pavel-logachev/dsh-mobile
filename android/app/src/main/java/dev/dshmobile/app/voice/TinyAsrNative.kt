package dev.dshmobile.app.voice

/**
 * JNI bridge to libdsh_tinyasr.so (Telegram tinyasr, GPL-3.0-or-later).
 * Loads gracefully: unit tests on desktop JVM see [available] == false without crashing.
 */
internal object TinyAsrNative {
    val available: Boolean = try {
        System.loadLibrary("dsh_tinyasr")
        true
    } catch (_: UnsatisfiedLinkError) {
        false
    } catch (_: SecurityException) {
        false
    }

    external fun nativeLoad(asrPath: String, vadPath: String, threads: Int): Long
    external fun nativeFree(handle: Long)
    external fun nativeTranscribe(handle: Long, pcm16: ShortArray, langs: String): String
    external fun nativeSessionCreate(modelHandle: Long, langs: String, startLang: String): Long
    external fun nativeSessionPush(sessionHandle: Long, pcm16: ShortArray): String
    external fun nativeSessionFinish(sessionHandle: Long): String
    external fun nativeSessionCancel(sessionHandle: Long)

    internal data class StreamDelta(val committed: String, val partial: String)

    internal fun parseWire(wire: String?): StreamDelta {
        if (wire.isNullOrEmpty()) return StreamDelta("", "")
        val sep = wire.indexOf('\u001F')
        if (sep < 0) return StreamDelta(wire.trim(), "")
        return StreamDelta(
            committed = wire.substring(0, sep).trim(),
            partial = wire.substring(sep + 1).trim(),
        )
    }
}
