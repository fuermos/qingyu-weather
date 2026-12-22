package com.qingyu.weather.tts

data class EdgeVoiceOption(val id: String, val label: String)

object EdgeTtsOptions {
    const val ENGINE_SYSTEM = "system"
    const val ENGINE_EDGE = "edge"
    const val DEFAULT_VOICE = "zh-CN-XiaoxiaoNeural"

    val voices = listOf(
        EdgeVoiceOption("zh-CN-XiaoxiaoNeural", "晓晓 · 女声"),
        EdgeVoiceOption("zh-CN-XiaoyiNeural", "晓伊 · 女声"),
        EdgeVoiceOption("zh-CN-YunxiNeural", "云希 · 男声"),
        EdgeVoiceOption("zh-CN-YunjianNeural", "云健 · 男声")
    )

    fun voiceLabel(id: String): String =
        voices.firstOrNull { it.id == id }?.label ?: voices.first().label

    fun normalizeEngine(id: String?): String = if (id == ENGINE_EDGE) ENGINE_EDGE else ENGINE_SYSTEM

    fun normalizeVoice(id: String?): String =
        voices.firstOrNull { it.id == id }?.id ?: DEFAULT_VOICE
}