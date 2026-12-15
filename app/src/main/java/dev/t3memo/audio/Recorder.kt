package dev.t3memo.audio

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs

const val SAMPLE_RATE = 16000

/** Records 16 kHz mono PCM16, the input format every catalog model expects. */
class Recorder(private val scope: CoroutineScope) {
    private var record: AudioRecord? = null
    private var job: Job? = null
    private val pcm = ByteArrayOutputStream()

    private val _level = MutableStateFlow(0f)
    val level: StateFlow<Float> = _level

    private val _startedAt = MutableStateFlow<Long?>(null)
    /** When the running recording began, or null while idle. */
    val startedAt: StateFlow<Long?> = _startedAt

    @SuppressLint("MissingPermission")
    fun start() {
        val min = AudioRecord.getMinBufferSize(
            SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT,
        )
        val rec = AudioRecord(
            MediaRecorder.AudioSource.VOICE_RECOGNITION, SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, min * 2,
        )
        record = rec
        pcm.reset()
        rec.startRecording()
        _startedAt.value = System.currentTimeMillis()
        job = scope.launch(Dispatchers.IO) {
            val buf = ShortArray(1600)
            val bytes = ByteBuffer.allocate(buf.size * 2).order(ByteOrder.LITTLE_ENDIAN)
            while (isActive) {
                val n = rec.read(buf, 0, buf.size)
                if (n <= 0) continue
                var peak = 0
                bytes.clear()
                for (i in 0 until n) {
                    bytes.putShort(buf[i])
                    peak = maxOf(peak, abs(buf[i].toInt()))
                }
                synchronized(pcm) { pcm.write(bytes.array(), 0, n * 2) }
                _level.value = peak / 32768f
            }
        }
    }

    /** Stops and writes a WAV file. Returns the duration in ms. */
    suspend fun stop(out: File): Long {
        // A second Stop tap finds no job and saves nothing.
        val running = job ?: return 0
        job = null
        running.cancelAndJoin()
        record?.run {
            runCatching { stop() }
            release()
        }
        record = null
        _level.value = 0f
        _startedAt.value = null
        val data = synchronized(pcm) { pcm.toByteArray() }
        writeWav(out, data)
        return data.size / 2 * 1000L / SAMPLE_RATE
    }
}

private fun writeWav(out: File, data: ByteArray) {
    val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
    header.put("RIFF".toByteArray()).putInt(36 + data.size).put("WAVE".toByteArray())
    header.put("fmt ".toByteArray()).putInt(16).putShort(1).putShort(1)
        .putInt(SAMPLE_RATE).putInt(SAMPLE_RATE * 2).putShort(2).putShort(16)
    header.put("data".toByteArray()).putInt(data.size)
    out.outputStream().use {
        it.write(header.array())
        it.write(data)
    }
}

fun readWav(file: File): FloatArray {
    RandomAccessFile(file, "r").use { f ->
        val len = (f.length() - 44).coerceAtLeast(0).toInt()
        val bytes = ByteArray(len)
        f.seek(44)
        f.readFully(bytes)
        val shorts = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
        return FloatArray(shorts.remaining()) { shorts.get(it) / 32768f }
    }
}
