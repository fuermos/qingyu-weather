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
    val description: String,
    val recommendedFor: String,
    val film: MiliModelSpec
)

/**
 * mili-tts v0.3.1 的共享双语 trunk、九个精修音色 FiLM 适配器与多音字模型。
 * 官方三音色取自 https://huggingface.co/kevinzhow/mili-tts/tree/v0.3.1（Apache-2.0），
 * 其余六个自定义音色（anchor_m / vivian / serena / sharp_f / night_f / child_m）
 * 由本机 mili-tts FiLM 训练管线产出，需沿用同一双语 trunk。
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
            description = "官方默认女声，自然清晰、通用百搭",
            recommendedFor = "适合：默认播报、日常助读、新闻天气、课程讲解",
            film = MiliModelSpec(
                name = "mili-tts-zh-en-v0.3.0-suqing-pn1p0-q8_0.film.gguf",
                size = 128_992L,
                sha256 = "0bda8bbb64a0ef5a8d24eca13f08332145273f5da3faa57625a42e9263547c08"
            )
        ),
        MiliVoiceOption(
            id = "linxi",
            label = "林溪 · 女声",
            description = "官方女声，清甜柔和、偏年轻",
            recommendedFor = "适合：课程讲解、日常助读、生活服务、情感内容",
            film = MiliModelSpec(
                name = "mili-tts-zh-en-v0.3.0-linxi-pn1p0-q8_0.film.gguf",
                size = 128_992L,
                sha256 = "7165b0314f631c36df56e6b89367e212087c939e13638d444d749d0fd1bae85b"
            )
        ),
        MiliVoiceOption(
            id = "luchuan",
            label = "陆川 · 男声",
            description = "官方男声，沉稳清晰、偏成熟",
            recommendedFor = "适合：新闻播报、课程讲解、纪录片旁白、商务播报",
            film = MiliModelSpec(
                name = "mili-tts-zh-en-v0.3.0-luchuan-pn1p0-q8_0.film.gguf",
                size = 128_992L,
                sha256 = "6e58988e787758a763e47332b47d80ca2c78d8492eabbaed4d6e4835bc118df6"
            )
        ),
        MiliVoiceOption(
            id = "anchor_m",
            label = "新闻播音男声 · 男声",
            description = "四十岁左右新闻播音员男声，宽厚明亮、字正腔圆、沉稳大气",
            recommendedFor = "适合：新闻播报、资讯播报、课程讲解、正式通知",
            film = MiliModelSpec(
                name = "mili-tts-zh-en-v0.3.0-anchor_m-pn1p0-q8_0.film.gguf",
                size = 129_024L,
                sha256 = "5069e8a5706aadedf32da85cce6d3bc2bcd21037612328b31a0f4d65d8ca3573"
            )
        ),
        MiliVoiceOption(
            id = "vivian",
            label = "薇薇安 Vivian · 女声",
            description = "明亮、略带棱角的年轻女声",
            recommendedFor = "适合：新闻播报、天气播报、日常助读、课程讲解",
            film = MiliModelSpec(
                name = "mili-tts-zh-en-v0.3.0-vivian-pn1p0-q8_0.film.gguf",
                size = 128_992L,
                sha256 = "d03fc5f8bd3e40ae16a283ac2eecf2c272847ce546067bca3514df01db4ce84f"
            )
        ),
        MiliVoiceOption(
            id = "serena",
            label = "瑟琳娜 Serena · 女声",
            description = "温暖柔和的年轻女声",
            recommendedFor = "适合：课程讲解、日常助读、生活服务、品牌播报",
            film = MiliModelSpec(
                name = "mili-tts-zh-en-v0.3.0-serena-pn1p0-q8_0.film.gguf",
                size = 128_992L,
                sha256 = "58601f248f8b1ee3cd320932b0e182e0b9debc59611f54e1c095e0546a461dde"
            )
        ),
        MiliVoiceOption(
            id = "sharp_f",
            label = "干练职场女声 · 女声",
            description = "三十岁左右干练职场女性，清冷知性、吐字利落、自信笃定、语速适中偏快",
            recommendedFor = "适合：商务播报、课程讲解、效率资讯、企业培训",
            film = MiliModelSpec(
                name = "mili-tts-zh-en-v0.3.0-sharp_f-pn1p0-q8_0.film.gguf",
                size = 128_992L,
                sha256 = "bb68b7f04ca54d498fa7c9672ac543404c90ff114b6e23bdc119938d322f0f7d"
            )
        ),
        MiliVoiceOption(
            id = "night_f",
            label = "深夜电台女声 · 女声",
            description = "三十岁左右深夜电台女主持人，轻柔细腻带气声、舒缓治愈",
            recommendedFor = "适合：深夜电台、助眠放松、情感陪伴、夜间播报",
            film = MiliModelSpec(
                name = "mili-tts-zh-en-v0.3.0-night_f-pn1p0-q8_0.film.gguf",
                size = 128_992L,
                sha256 = "c7140749ea61965ff7c61fcf5636d9397ea9747be6f070343b0219922957aa1c"
            )
        ),
        MiliVoiceOption(
            id = "child_m",
            label = "童声小男孩 · 男童",
            description = "七八岁小男孩，童声稚嫩清脆、奶声奶气、天真活泼",
            recommendedFor = "适合：儿童故事、绘本朗读、亲子互动、动画配音",
            film = MiliModelSpec(
                name = "mili-tts-zh-en-v0.3.0-child_m-pn1p0-q8_0.film.gguf",
                size = 128_992L,
                sha256 = "61346860cfd471680eade90db011803c201f266584358ac69fbe7e9612fc08cb"
            )
        )
    )

    fun voice(id: String?): MiliVoiceOption =
        voices.firstOrNull { it.id == id } ?: voices.first()

    fun allSpecs(): List<MiliModelSpec> = listOf(trunk, yomi) + voices.map { it.film }

    fun expectedMarker(): String =
        "mili-tts-${VERSION_DIR}|" + allSpecs().joinToString("|") { "${it.name}:${it.size}:${it.sha256}" }
}
