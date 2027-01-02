package com.qingyu.weather.tts

data class EdgeVoiceOption(
    val id: String,
    val label: String,
    val description: String = "",
    val recommendedFor: String = ""
)

object EdgeTtsOptions {
    const val ENGINE_SYSTEM = "system"
    const val ENGINE_EDGE = "edge"
    const val ENGINE_MILI = "mili"
    const val DEFAULT_VOICE = "zh-CN-XiaoxiaoNeural"
    const val DEFAULT_MILI_VOICE = MiliTtsModels.DEFAULT_VOICE

    val voices = listOf(
        EdgeVoiceOption("zh-CN-XiaoxiaoNeural", "晓晓 · 女声"),
        EdgeVoiceOption("zh-CN-XiaoyiNeural", "晓伊 · 女声"),
        EdgeVoiceOption("zh-CN-YunxiNeural", "云希 · 男声"),
        EdgeVoiceOption("zh-CN-YunjianNeural", "云健 · 男声")
    )

    val miliVoices: List<EdgeVoiceOption> = MiliTtsModels.voices.map {
        EdgeVoiceOption(it.id, it.label, it.description, it.recommendedFor)
    }

    /** English 模式下沿用用户选择的音色序号，映射到对应的英文在线音色。 */
    private val englishVoices = mapOf(
        "zh-CN-XiaoxiaoNeural" to "en-US-AriaNeural",
        "zh-CN-XiaoyiNeural" to "en-US-JennyNeural",
        "zh-CN-YunxiNeural" to "en-US-GuyNeural",
        "zh-CN-YunjianNeural" to "en-US-DavisNeural"
    )

    fun voiceForLanguage(id: String, english: Boolean): String {
        val normalized = normalizeVoice(id)
        if (!english) return normalized
        return englishVoices[normalized] ?: "en-US-AriaNeural"
    }

    fun isKnownVoice(id: String): Boolean =
        voices.any { it.id == id } || englishVoices.values.any { it == id }

    fun voiceLabel(id: String): String =
        voices.firstOrNull { it.id == id }?.label ?: voices.first().label

    fun normalizeEngine(id: String?): String = when (id) {
        ENGINE_EDGE -> ENGINE_EDGE
        ENGINE_MILI -> ENGINE_MILI
        else -> ENGINE_SYSTEM
    }

    fun normalizeVoice(id: String?): String =
        voices.firstOrNull { it.id == id }?.id ?: DEFAULT_VOICE

    fun normalizeMiliVoice(id: String?): String =
        miliVoices.firstOrNull { it.id == id }?.id ?: DEFAULT_MILI_VOICE
}
