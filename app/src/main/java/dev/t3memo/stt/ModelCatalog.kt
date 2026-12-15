package dev.t3memo.stt

enum class ModelKind { TRANSDUCER, WHISPER, MOONSHINE, SENSE_VOICE }

data class ModelFile(val name: String, val bytes: Long)

data class SttModel(
    val id: String,
    val name: String,
    val languages: String,
    val kind: ModelKind,
    val repo: String,
    val files: List<ModelFile>,
) {
    val bytes get() = files.sumOf { it.bytes }
    fun url(file: ModelFile) = "https://huggingface.co/csukuangfj/$repo/resolve/main/${file.name}"
}

/** sherpa-onnx exports, fetched file by file from Hugging Face. */
val CATALOG = listOf(
    SttModel(
        "parakeet-v3", "Parakeet TDT 0.6B v3", "25 European languages", ModelKind.TRANSDUCER,
        "sherpa-onnx-nemo-parakeet-tdt-0.6b-v3-int8",
        listOf(
            ModelFile("encoder.int8.onnx", 653_312_901),
            ModelFile("decoder.int8.onnx", 11_845_274),
            ModelFile("joiner.int8.onnx", 6_355_277),
            ModelFile("tokens.txt", 93_939),
        ),
    ),
    SttModel(
        "parakeet-v2", "Parakeet TDT 0.6B v2", "English", ModelKind.TRANSDUCER,
        "sherpa-onnx-nemo-parakeet-tdt-0.6b-v2-int8",
        listOf(
            ModelFile("encoder.int8.onnx", 652_282_309),
            ModelFile("decoder.int8.onnx", 7_257_753),
            ModelFile("joiner.int8.onnx", 1_739_080),
            ModelFile("tokens.txt", 9_384),
        ),
    ),
    SttModel(
        "whisper-small", "Whisper Small", "99 languages", ModelKind.WHISPER,
        "sherpa-onnx-whisper-small",
        listOf(
            ModelFile("small-encoder.int8.onnx", 112_442_483),
            ModelFile("small-decoder.int8.onnx", 262_226_114),
            ModelFile("small-tokens.txt", 816_730),
        ),
    ),
    SttModel(
        "whisper-base", "Whisper Base", "99 languages", ModelKind.WHISPER,
        "sherpa-onnx-whisper-base",
        listOf(
            ModelFile("base-encoder.int8.onnx", 29_120_534),
            ModelFile("base-decoder.int8.onnx", 130_672_026),
            ModelFile("base-tokens.txt", 816_730),
        ),
    ),
    SttModel(
        "whisper-tiny", "Whisper Tiny", "99 languages", ModelKind.WHISPER,
        "sherpa-onnx-whisper-tiny",
        listOf(
            ModelFile("tiny-encoder.int8.onnx", 12_937_772),
            ModelFile("tiny-decoder.int8.onnx", 89_855_401),
            ModelFile("tiny-tokens.txt", 816_730),
        ),
    ),
    SttModel(
        "sense-voice", "SenseVoice Small", "Chinese, English, Japanese, Korean, Cantonese",
        ModelKind.SENSE_VOICE, "sherpa-onnx-sense-voice-zh-en-ja-ko-yue-2024-07-17",
        listOf(
            ModelFile("model.int8.onnx", 239_233_841),
            ModelFile("tokens.txt", 315_894),
        ),
    ),
    SttModel(
        "moonshine-base", "Moonshine Base", "English", ModelKind.MOONSHINE,
        "sherpa-onnx-moonshine-base-en-int8",
        listOf(
            ModelFile("preprocess.onnx", 14_077_290),
            ModelFile("encode.int8.onnx", 50_311_494),
            ModelFile("uncached_decode.int8.onnx", 122_120_451),
            ModelFile("cached_decode.int8.onnx", 99_983_837),
            ModelFile("tokens.txt", 436_688),
        ),
    ),
    SttModel(
        "moonshine-tiny", "Moonshine Tiny", "English", ModelKind.MOONSHINE,
        "sherpa-onnx-moonshine-tiny-en-int8",
        listOf(
            ModelFile("preprocess.onnx", 6_800_738),
            ModelFile("encode.int8.onnx", 18_249_187),
            ModelFile("uncached_decode.int8.onnx", 53_216_096),
            ModelFile("cached_decode.int8.onnx", 45_264_830),
            ModelFile("tokens.txt", 436_688),
        ),
    ),
)

const val DEFAULT_MODEL = "parakeet-v3"
