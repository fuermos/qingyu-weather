package com.qingyu.weather.tts

/** 随 APK 内置的 mili-tts v0.3.1 模型文件规格。 */
data class MiliModelSpec(
    val name: String,
    val size: Long,
    val sha256: String
)

data class MiliVoiceOption(
    val id: String,
    val label: String,
    val film: MiliModelSpec
)

/**
 * mili-tts v0.3.1 的共享双语 trunk、三个精修音色 FiLM 适配器与多音字模型。
 * 所有文件均取自 https://huggingface.co/kevinzhow/mili-tts/tree/v0.3.1（Apache-2.0），
 * 校验和与大小在这里固定；单元测试会核对 assets 目录里的实际文件。
 */
object MiliTtsModels {
    const val VERSION_DIR = "v0.3.1"
    const val ASSET_DIR = "mili_tts"
    const val DEFAULT_VOICE = "suqing"

    val trunk = MiliModelSpec(
        name = "mili-tts-zh-en-v0.3.0-trunk-pn1p0-q8_0.gguf",
        size = 5_067_648L,
        sha256 = "7d906c8c849f80d1bec8a5b61e368c3bcbd0ac3d2d1cdcf8dfcf5fe550d3b5a6"
    )

    val yomi = MiliModelSpec(
        name = "mili-yomi-zh-q8_0.gguf",
        size = 3_003_648L,
        sha256 = "3b0047ca00e52fbb7b19c74f8d8ccabff23720aa92dfbd1479df695614a54003"
    )

    val voices: List<MiliVoiceOption> = listOf(
        MiliVoiceOption(
            id = "suqing",
            label = "苏晴 · 女声",
            film = MiliModelSpec(
                name = "mili-tts-zh-en-v0.3.0-suqing-pn1p0-q8_0.film.gguf",
                size = 128_992L,
                sha256 = "0bda8bbb64a0ef5a8d24eca13f08332145273f5da3faa57625a42e9263547c08"
            )
        ),
        MiliVoiceOption(
            id = "linxi",
            label = "林溪 · 女声",
            film = MiliModelSpec(
                name = "mili-tts-zh-en-v0.3.0-linxi-pn1p0-q8_0.film.gguf",
                size = 128_992L,
                sha256 = "7165b0314f631c36df56e6b89367e212087c939e13638d444d749d0fd1bae85b"
            )
        ),
        MiliVoiceOption(
            id = "luchuan",
            label = "陆川 · 男声",
            film = MiliModelSpec(
                name = "mili-tts-zh-en-v0.3.0-luchuan-pn1p0-q8_0.film.gguf",
                size = 128_992L,
                sha256 = "6e58988e787758a763e47332b47d80ca2c78d8492eabbaed4d6e4835bc118df6"
            )
        )
    )

    fun voice(id: String?): MiliVoiceOption =
        voices.firstOrNull { it.id == id } ?: voices.first()

    fun allSpecs(): List<MiliModelSpec> = listOf(trunk, yomi) + voices.map { it.film }

    fun expectedMarker(): String =
        "mili-tts-${VERSION_DIR}|" + allSpecs().joinToString("|") { "${it.name}:${it.size}:${it.sha256}" }
}
