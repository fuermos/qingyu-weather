pub mod capi;
pub mod engine;
pub mod ffi;
pub mod frontend;
pub mod synth;
pub mod wav;

#[cfg(target_os = "android")]
pub mod jni_bridge;

pub use chibi_tts::film::{BaseVoice, FilmMeta};
pub use engine::{
    CALIBRATED_SPEED_CS, CALIBRATED_SPEED_EN, CALIBRATED_SPEED_ZH, CalibratedLanguage, ChibiEngine,
    EngineError, ErrorCode, Layer1Span, SynthesisOutput, SynthesisParams, TimingSpan,
    calibrated_speed_for_text, detect_text_language, resolve_speed,
};
pub use ffi::{
    ChibiTtsHandle, chibi_tts_create, chibi_tts_create_mandarin, chibi_tts_destroy,
    chibi_tts_free_buffer, chibi_tts_free_string, chibi_tts_last_error, chibi_tts_sample_rate,
    chibi_tts_synthesize_layer1_wav, chibi_tts_synthesize_layer1_with_timestamps,
    chibi_tts_synthesize_mandarin_wav, chibi_tts_synthesize_mandarin_with_timestamps,
    chibi_tts_synthesize_wav, chibi_tts_synthesize_wav_with_timestamps, chibi_tts_voices_csv,
};
