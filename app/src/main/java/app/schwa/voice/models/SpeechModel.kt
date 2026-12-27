package app.schwa.voice.models

import androidx.annotation.StringRes
import app.schwa.voice.R

/** How sherpa-onnx should load a model. A new kind of model needs a branch in SpeechEngine. */
enum class EngineType { PARAKEET, WHISPER }

data class ModelFile(val name: String, val size: Long, val sha256: String)

/**
 * A speech model people can install. Everything the app shows about a model lives here,
 * so adding one is a single entry in [ModelCatalog].
 */
data class SpeechModel(
    val id: String,
    val title: String,
    @param:StringRes val tagline: Int,
    val technicalName: String,
    val license: String,
    val engine: EngineType,
    val repo: String,
    val revision: String,
    val encoder: String,
    val decoder: String,
    val joiner: String = "",
    val tokens: String,
    val files: List<ModelFile>,
    val languages: List<String>,
    /** 1 (weakest) to 4 (strongest), relative to the other models in the catalogue. */
    val accuracy: Int,
    val speed: Int,
    val minRamGb: Int,
) {
    val downloadSize: Long get() = files.sumOf { it.size }

    fun supports(language: String) = language in languages

    fun url(file: ModelFile) = "https://huggingface.co/$repo/resolve/$revision/${file.name}"
}

object ModelCatalog {

    private val parakeetLanguages = listOf(
        "bg", "hr", "cs", "da", "nl", "en", "et", "fi", "fr", "de", "el", "hu", "it",
        "lv", "lt", "mt", "pl", "pt", "ro", "sk", "sl", "es", "sv", "ru", "uk",
    )

    private val whisperLanguages = listOf(
        "en", "zh", "de", "es", "ru", "ko", "fr", "ja", "pt", "tr", "pl", "ca", "nl", "ar", "sv",
        "it", "id", "hi", "fi", "vi", "he", "uk", "el", "ms", "cs", "ro", "da", "hu", "ta", "no",
        "th", "ur", "hr", "bg", "lt", "la", "mi", "ml", "cy", "sk", "te", "fa", "lv", "bn", "sr",
        "az", "sl", "kn", "et", "mk", "br", "eu", "is", "hy", "ne", "mn", "bs", "kk", "sq", "sw",
        "gl", "mr", "pa", "si", "km", "sn", "yo", "so", "af", "oc", "ka", "be", "tg", "sd", "gu",
        "am", "yi", "lo", "uz", "fo", "ht", "ps", "tk", "nn", "mt", "sa", "lb", "my", "bo", "tl",
        "mg", "as", "tt", "haw", "ln", "ha", "ba", "jw", "su",
    )

    val parakeet = SpeechModel(
        id = "parakeet-v3",
        title = "Parakeet",
        tagline = R.string.tagline_parakeet,
        technicalName = "NVIDIA Parakeet TDT 0.6B v3",
        license = "CC BY 4.0",
        engine = EngineType.PARAKEET,
        repo = "csukuangfj/sherpa-onnx-nemo-parakeet-tdt-0.6b-v3-int8",
        revision = "1b9656b62082e659d631466eedad15e7fa75b2e0",
        encoder = "encoder.int8.onnx",
        decoder = "decoder.int8.onnx",
        joiner = "joiner.int8.onnx",
        tokens = "tokens.txt",
        files = listOf(
            ModelFile("tokens.txt", 93_939, "d58544679ea4bc6ac563d1f545eb7d474bd6cfa467f0a6e2c1dc1c7d37e3c35d"),
            ModelFile("joiner.int8.onnx", 6_355_277, "cbd02f3696e9944970111fb439d9c3fd365a80374565f13f2b9c7007d253fc98"),
            ModelFile("decoder.int8.onnx", 11_845_274, "0222a86147299d4dee90edf95b6d13827edb42ad8b7c9cf0b2582f030937c0b5"),
            ModelFile("encoder.int8.onnx", 653_312_901, "75746d7d8c3c386eb12e4a853f97bc821c577f2635aba078777ed3466c5dfd2f"),
        ),
        languages = parakeetLanguages,
        accuracy = 4,
        speed = 4,
        minRamGb = 5,
    )

    val whisperSmall = SpeechModel(
        id = "whisper-small",
        title = "Whisper Small",
        tagline = R.string.tagline_whisper_small,
        technicalName = "OpenAI Whisper small",
        license = "MIT",
        engine = EngineType.WHISPER,
        repo = "csukuangfj/sherpa-onnx-whisper-small",
        revision = "8f3c18b358db4d1f2fc1eae49d75cd20989e4309",
        encoder = "small-encoder.int8.onnx",
        decoder = "small-decoder.int8.onnx",
        tokens = "small-tokens.txt",
        files = listOf(
            ModelFile("small-tokens.txt", 816_730, "b34b360dbb493e781e479794586d661700670d65564001f23024971d1f2fa126"),
            ModelFile("small-encoder.int8.onnx", 112_442_483, "4cbe7b22fa9026b843b60a68640c747de05bafb1a11b57edc0e66c232d9f33a9"),
            ModelFile("small-decoder.int8.onnx", 262_226_114, "acad50b5c782696e91b55914cc5ab4f756f1532f76e22aa6fc615f39fb69a8ee"),
        ),
        languages = whisperLanguages,
        accuracy = 3,
        speed = 1,
        minRamGb = 4,
    )

    val whisperBase = SpeechModel(
        id = "whisper-base",
        title = "Whisper Base",
        tagline = R.string.tagline_whisper_base,
        technicalName = "OpenAI Whisper base",
        license = "MIT",
        engine = EngineType.WHISPER,
        repo = "csukuangfj/sherpa-onnx-whisper-base",
        revision = "bb53ee204431c90d314c1cc08d28d23e5b7927cc",
        encoder = "base-encoder.int8.onnx",
        decoder = "base-decoder.int8.onnx",
        tokens = "base-tokens.txt",
        files = listOf(
            ModelFile("base-tokens.txt", 816_730, "b34b360dbb493e781e479794586d661700670d65564001f23024971d1f2fa126"),
            ModelFile("base-encoder.int8.onnx", 29_120_534, "0b8fb1304b6109976038efff5ace81720e00386f3ff6b54ee8c75291ca0a1e11"),
            ModelFile("base-decoder.int8.onnx", 130_672_026, "9759d217388a01b3a4c7c15533201067b48ae819c4daafc8624e64b9409dc02d"),
        ),
        languages = whisperLanguages,
        accuracy = 2,
        speed = 3,
        minRamGb = 2,
    )

    val all = listOf(parakeet, whisperSmall, whisperBase)

    fun byId(id: String?) = all.firstOrNull { it.id == id }

    /** The best model for this language that the phone has enough memory to run. */
    fun recommended(language: String, ramGb: Int): SpeechModel =
        all.firstOrNull { it.supports(language) && ramGb >= it.minRamGb } ?: whisperBase
}
