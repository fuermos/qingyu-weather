package com.qingyu.weather.tts

/** JNI 入口：由 native/mili_tts 的 Rust 库 libmili_tts.so 提供。 */
object MiliTtsNative {
    init {
        System.loadLibrary("mili_tts")
    }

    /**
     * 合成 24 kHz 单声道 PCM16 WAV 字节。中文与英文自动选择对应前端；
     * 失败时抛 IllegalStateException，由调用方回退系统 TTS。
     */
    @JvmStatic
    external fun nativeSynthesize(
        trunkPath: String,
        filmPath: String,
        yomiPath: String,
        text: String
    ): ByteArray?
}
