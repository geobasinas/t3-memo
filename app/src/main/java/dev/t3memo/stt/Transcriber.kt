package dev.t3memo.stt

import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineMoonshineModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import com.k2fsa.sherpa.onnx.OfflineSenseVoiceModelConfig
import com.k2fsa.sherpa.onnx.OfflineTransducerModelConfig
import com.k2fsa.sherpa.onnx.OfflineWhisperModelConfig
import dev.t3memo.audio.SAMPLE_RATE
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

class Transcriber(private val store: ModelStore) {
    private val lock = Mutex()
    private var loadedId: String? = null
    private var recognizer: OfflineRecognizer? = null

    suspend fun transcribe(model: SttModel, samples: FloatArray): String = lock.withLock {
        withContext(Dispatchers.Default) {
            val rec = load(model)
            chunks(samples).joinToString(" ") { chunk ->
                val stream = rec.createStream()
                try {
                    stream.acceptWaveform(chunk, SAMPLE_RATE)
                    rec.decode(stream)
                    rec.getResult(stream).text.trim()
                } finally {
                    stream.release()
                }
            }.trim()
        }
    }

    /** Waits for a running transcription, so the recognizer is never freed under it. */
    suspend fun unload(id: String) = lock.withLock {
        if (loadedId == id) {
            recognizer?.release()
            recognizer = null
            loadedId = null
        }
    }

    private fun load(model: SttModel): OfflineRecognizer {
        recognizer?.let { if (loadedId == model.id) return it else it.release() }
        val dir = store.dir(model)
        // Whisper files carry a size prefix ("tiny-encoder…"); "uncached_decode…" must not match "cached_decode…".
        fun path(suffix: String) =
            File(dir, model.files.first { it.name == suffix || it.name.endsWith("-$suffix") }.name).absolutePath
        val threads = Runtime.getRuntime().availableProcessors().coerceIn(1, 4)
        val config = when (model.kind) {
            ModelKind.TRANSDUCER -> OfflineModelConfig(
                transducer = OfflineTransducerModelConfig(
                    encoder = path("encoder.int8.onnx"),
                    decoder = path("decoder.int8.onnx"),
                    joiner = path("joiner.int8.onnx"),
                ),
                tokens = path("tokens.txt"), modelType = "nemo_transducer", numThreads = threads,
            )
            ModelKind.WHISPER -> OfflineModelConfig(
                whisper = OfflineWhisperModelConfig(
                    encoder = path("encoder.int8.onnx"),
                    decoder = path("decoder.int8.onnx"),
                    language = "", // empty lets Whisper detect the language
                ),
                tokens = path("tokens.txt"), modelType = "whisper", numThreads = threads,
            )
            ModelKind.MOONSHINE -> OfflineModelConfig(
                moonshine = OfflineMoonshineModelConfig(
                    preprocessor = path("preprocess.onnx"),
                    encoder = path("encode.int8.onnx"),
                    uncachedDecoder = path("uncached_decode.int8.onnx"),
                    cachedDecoder = path("cached_decode.int8.onnx"),
                ),
                tokens = path("tokens.txt"), numThreads = threads,
            )
            ModelKind.SENSE_VOICE -> OfflineModelConfig(
                senseVoice = OfflineSenseVoiceModelConfig(
                    model = path("model.int8.onnx"), useInverseTextNormalization = true,
                ),
                tokens = path("tokens.txt"), numThreads = threads,
            )
        }
        return OfflineRecognizer(null, OfflineRecognizerConfig(modelConfig = config)).also {
            recognizer = it
            loadedId = model.id
        }
    }
}

/**
 * Splits long audio into pieces of at most 28 s, cutting at the quietest 100 ms after the
 * 18 s mark, because Whisper and Moonshine only take about 30 s per call.
 */
internal fun chunks(samples: FloatArray): List<FloatArray> {
    val max = 28 * SAMPLE_RATE
    val searchFrom = 18 * SAMPLE_RATE
    val window = SAMPLE_RATE / 10
    val out = mutableListOf<FloatArray>()
    var start = 0
    while (samples.size - start > max) {
        var best = start + max
        var bestEnergy = Float.MAX_VALUE
        var pos = start + searchFrom
        while (pos + window <= start + max) {
            var energy = 0f
            for (i in pos until pos + window) energy += samples[i] * samples[i]
            if (energy < bestEnergy) {
                bestEnergy = energy
                best = pos + window / 2
            }
            pos += window
        }
        out += samples.copyOfRange(start, best)
        start = best
    }
    if (samples.size - start > SAMPLE_RATE / 10) out += samples.copyOfRange(start, samples.size)
    return out
}
