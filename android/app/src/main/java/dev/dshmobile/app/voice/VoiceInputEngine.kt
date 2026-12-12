package dev.dshmobile.app.voice

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.BufferedInputStream
import java.io.File
import java.io.InputStream
import java.util.zip.GZIPInputStream
import kotlin.math.sqrt

internal sealed interface VoiceState {
    data object Idle : VoiceState
    data object Preparing : VoiceState
    data class Recording(
        val elapsedMs: Long,
        val level: Float,
        val previewText: String,
    ) : VoiceState
    data object Finishing : VoiceState
    data class Error(val reason: VoiceError) : VoiceState
}

internal enum class VoiceError {
    UNAVAILABLE,
    MICROPHONE_BUSY,
    EMPTY_RESULT,
    FAILED,
}

/** Joins recognized speech cleanly onto an existing draft without exceeding the 32 KB prompt limit. */
internal fun appendDictatedText(existing: String, dictated: String, maxBytes: Int = 32_768): String {
    val clean = dictated.trim()
    if (clean.isEmpty()) return existing
    val joined = when {
        existing.isBlank() -> clean
        existing.last().isWhitespace() -> existing + clean
        else -> "$existing $clean"
    }
    if (joined.toByteArray(Charsets.UTF_8).size <= maxBytes) return joined
    val sb = StringBuilder()
    var bytes = 0
    for (ch in joined) {
        val size = ch.toString().toByteArray(Charsets.UTF_8).size
        if (bytes + size > maxBytes) break
        sb.append(ch)
        bytes += size
    }
    return sb.toString()
}

internal fun joinTranscriptParts(committed: String, extra: String): String {
    val left = committed.trim()
    val right = extra.trim()
    return when {
        left.isEmpty() -> right
        right.isEmpty() -> left
        else -> "$left $right"
    }
}

internal fun computeRmsLevel(samples: ShortArray, count: Int): Float {
    if (count <= 0) return 0f
    var sumSq = 0.0
    for (i in 0 until count) {
        val v = samples[i].toDouble() / 32768.0
        sumSq += v * v
    }
    val rms = sqrt(sumSq / count)
    // Map typical speech RMS (~0.01..0.25) smoothly into 0..1 for the equalizer bars.
    return ((rms * 5.0).toFloat()).coerceIn(0f, 1f)
}

/**
 * Process-scoped holder for the loaded tinyasr model so switching chats does not reload 38 MB.
 */
internal object TinyAsrModelStore {
    private const val ASSET_DIR = "tinyasr"
    private const val ASR_GZ = "en-ru-uk.tzf.gz"
    private const val VAD_GZ = "silero_vad.onnx.gz"
    private const val ASR_OUT = "en-ru-uk.tzf"
    private const val VAD_OUT = "silero_vad.onnx"

    private val mutex = Mutex()
    @Volatile
    private var modelHandle: Long = 0L

    internal fun resolveAssetName(entries: Set<String>, plainName: String, gzName: String): String? = when {
        plainName in entries -> plainName
        gzName in entries -> gzName
        else -> null
    }

    internal fun openMaybeGzip(stream: InputStream): InputStream {
        val buffered = BufferedInputStream(stream, 64 * 1024)
        buffered.mark(2)
        val b0 = buffered.read()
        val b1 = buffered.read()
        buffered.reset()
        return if (b0 == 0x1f && b1 == 0x8b) GZIPInputStream(buffered, 64 * 1024) else buffered
    }

    fun isBundled(context: Context): Boolean = runCatching {
        val entries = context.assets.list(ASSET_DIR)?.toSet().orEmpty()
        resolveAssetName(entries, ASR_OUT, ASR_GZ) != null &&
            resolveAssetName(entries, VAD_OUT, VAD_GZ) != null
    }.getOrDefault(false)

    suspend fun ensureLoaded(context: Context): Long = mutex.withLock {
        if (modelHandle != 0L) return modelHandle
        if (!TinyAsrNative.available) return 0L
        withContext(Dispatchers.IO) {
            val entries = runCatching { context.assets.list(ASSET_DIR)?.toSet().orEmpty() }.getOrDefault(emptySet())
            val asrEntry = resolveAssetName(entries, ASR_OUT, ASR_GZ) ?: return@withContext 0L
            val vadEntry = resolveAssetName(entries, VAD_OUT, VAD_GZ) ?: return@withContext 0L
            val targetDir = File(context.noBackupFilesDir, "tinyasr-v1").apply { mkdirs() }
            val asrFile = unpackIfNeeded(context, "$ASSET_DIR/$asrEntry", File(targetDir, ASR_OUT))
            val vadFile = unpackIfNeeded(context, "$ASSET_DIR/$vadEntry", File(targetDir, VAD_OUT))
            if (asrFile == null || vadFile == null) return@withContext 0L
            val threads = Runtime.getRuntime().availableProcessors().coerceIn(1, 2)
            val loaded = TinyAsrNative.nativeLoad(asrFile.absolutePath, vadFile.absolutePath, threads)
            modelHandle = loaded
            loaded
        }
    }

    private fun unpackIfNeeded(context: Context, assetPath: String, dest: File): File? {
        if (dest.isFile && dest.length() > 1024L) return dest
        val tmp = File(dest.parentFile, "${dest.name}.tmp")
        return runCatching {
            context.assets.open(assetPath).use { raw ->
                openMaybeGzip(raw).use { decoded ->
                    tmp.outputStream().use { out -> decoded.copyTo(out, 64 * 1024) }
                }
            }
            if (dest.exists()) dest.delete()
            if (!tmp.renameTo(dest)) {
                tmp.copyTo(dest, overwrite = true)
                tmp.delete()
            }
            dest
        }.onFailure {
            runCatching { tmp.delete() }
        }.getOrNull()
    }
}

/**
 * Self-contained on-device voice dictation session for a single composer surface.
 * Audio stays in RAM (never written to disk) and is processed strictly offline by tinyasr.
 */
internal class VoiceDictationController(
    private val context: Context,
    private val scope: CoroutineScope,
    private val languageTag: () -> String,
    private val onResult: (String) -> Unit,
) {
    private val _state = MutableStateFlow<VoiceState>(VoiceState.Idle)
    val state: StateFlow<VoiceState> = _state.asStateFlow()

    private var activeJob: Job? = null
    @Volatile
    private var stopRequested = false
    @Volatile
    private var cancelRequested = false

    val isSupported: Boolean
        get() = TinyAsrNative.available && TinyAsrModelStore.isBundled(context)

    fun clearError() {
        if (_state.value is VoiceState.Error) _state.value = VoiceState.Idle
    }

    fun start() {
        if (activeJob?.isActive == true) return
        stopRequested = false
        cancelRequested = false
        _state.value = VoiceState.Preparing
        activeJob = scope.launch {
            runDictation()
        }
    }

    fun finish() {
        if (_state.value is VoiceState.Recording || _state.value is VoiceState.Preparing) {
            stopRequested = true
        }
    }

    fun cancel() {
        cancelRequested = true
        stopRequested = true
        activeJob?.cancel()
        activeJob = null
        _state.value = VoiceState.Idle
    }

    @SuppressLint("MissingPermission")
    private suspend fun runDictation() {
        val handle = try {
            TinyAsrModelStore.ensureLoaded(context.applicationContext)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            0L
        }
        if (cancelRequested) {
            _state.value = VoiceState.Idle
            return
        }
        if (handle == 0L) {
            _state.value = VoiceState.Error(VoiceError.UNAVAILABLE)
            return
        }

        val lang = languageTag().lowercase()
        val startLang = if (lang.startsWith("en")) "en" else if (lang.startsWith("uk")) "uk" else "ru"
        val langs = when (startLang) {
            "en" -> "en,ru"
            "uk" -> "uk,ru,en"
            else -> "ru,en"
        }

        var sessionHandle = 0L
        var recorder: AudioRecord? = null
        try {
            val resultText = withContext(Dispatchers.IO) {
                val minBuf = AudioRecord.getMinBufferSize(
                    SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                )
                if (minBuf <= 0) return@withContext null
                val bufferBytes = maxOf(minBuf * 2, CHUNK_SAMPLES * 2 * 4)
                val rec = AudioRecord(
                    MediaRecorder.AudioSource.VOICE_RECOGNITION,
                    SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    bufferBytes,
                )
                if (rec.state != AudioRecord.STATE_INITIALIZED) {
                    rec.release()
                    return@withContext null
                }
                recorder = rec
                sessionHandle = TinyAsrNative.nativeSessionCreate(handle, langs, startLang)
                if (sessionHandle == 0L) return@withContext null

                rec.startRecording()
                val startedAt = System.currentTimeMillis()
                val chunk = ShortArray(CHUNK_SAMPLES)
                var committed = ""
                var lastPartial = ""
                _state.value = VoiceState.Recording(0L, 0f, "")

                while (!stopRequested && !cancelRequested && currentCoroutineContext().isActive) {
                    val elapsed = System.currentTimeMillis() - startedAt
                    if (elapsed >= MAX_RECORDING_MS) {
                        stopRequested = true
                        break
                    }
                    val read = rec.read(chunk, 0, chunk.size)
                    if (read > 0) {
                        val level = computeRmsLevel(chunk, read)
                        val slice = if (read == chunk.size) chunk else chunk.copyOf(read)
                        val delta = TinyAsrNative.parseWire(TinyAsrNative.nativeSessionPush(sessionHandle, slice))
                        if (delta.committed.isNotEmpty()) {
                            committed = joinTranscriptParts(committed, delta.committed)
                        }
                        if (delta.partial.isNotEmpty() || delta.committed.isNotEmpty()) {
                            lastPartial = delta.partial
                        }
                        _state.value = VoiceState.Recording(
                            elapsedMs = System.currentTimeMillis() - startedAt,
                            level = level,
                            previewText = joinTranscriptParts(committed, lastPartial),
                        )
                    } else if (read < 0) {
                        break
                    }
                }

                runCatching { rec.stop() }
                runCatching { rec.release() }
                recorder = null

                if (cancelRequested) {
                    if (sessionHandle != 0L) {
                        TinyAsrNative.nativeSessionCancel(sessionHandle)
                        sessionHandle = 0L
                    }
                    return@withContext ""
                }

                _state.value = VoiceState.Finishing
                val finalDelta = TinyAsrNative.parseWire(TinyAsrNative.nativeSessionFinish(sessionHandle))
                sessionHandle = 0L
                joinTranscriptParts(committed, joinTranscriptParts(finalDelta.committed, finalDelta.partial))
            }

            if (cancelRequested) {
                _state.value = VoiceState.Idle
                return
            }
            if (resultText == null) {
                _state.value = VoiceState.Error(VoiceError.MICROPHONE_BUSY)
            } else if (resultText.isBlank()) {
                _state.value = VoiceState.Error(VoiceError.EMPTY_RESULT)
            } else {
                _state.value = VoiceState.Idle
                onResult(resultText)
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            if (!cancelRequested) _state.value = VoiceState.Error(VoiceError.FAILED)
        } finally {
            runCatching { recorder?.stop() }
            runCatching { recorder?.release() }
            if (sessionHandle != 0L) {
                TinyAsrNative.nativeSessionCancel(sessionHandle)
                sessionHandle = 0L
            }
        }
    }

    private companion object {
        const val SAMPLE_RATE = 16_000
        const val CHUNK_SAMPLES = 2_560 // 160 ms chunks for responsive level meter & live streaming
        const val MAX_RECORDING_MS = 120_000L
    }
}
