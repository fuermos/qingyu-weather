//! 纯 Rust 合成核心：Android JNI 与主机端冒烟工具共用同一份逻辑。

use std::path::Path;

use crate::{CALIBRATED_SPEED_EN, CALIBRATED_SPEED_ZH, ChibiEngine, SynthesisParams};

pub const MAX_TEXT_CHARS: usize = 1200;

/// 晴屿天气的播报与预警文本在中文模式下会混入少量 ASCII（温度符号、百分比、城市拼音等），
/// 只要出现汉字就交给中文前端；纯英文界面文案才走英文前端。
pub fn is_english_text(text: &str) -> bool {
    let has_cjk = text.chars().any(|c| {
        ('\u{3400}'..='\u{4DBF}').contains(&c)
            || ('\u{4E00}'..='\u{9FFF}').contains(&c)
            || ('\u{F900}'..='\u{FAFF}').contains(&c)
    });
    let has_latin = text.chars().any(|c| c.is_ascii_alphabetic());
    !has_cjk && has_latin
}

/// 英文前端输出的重音级别为 1..=3；双语 InputSpec 的英文重音区间是 6..=8，需要整体 +5。
pub fn english_pitch(stress: &[u8]) -> Vec<u8> {
    stress
        .iter()
        .map(|&s| if s == 0 { 0 } else { (s + 5).min(8) })
        .collect()
}

pub fn wav_header(sample_rate: u32, data_bytes: usize) -> Result<Vec<u8>, String> {
    let data_bytes = u32::try_from(data_bytes).map_err(|_| "音频过长".to_string())?;
    let riff_size = data_bytes.checked_add(36).ok_or_else(|| "音频过长".to_string())?;
    let byte_rate = sample_rate.checked_mul(2).ok_or_else(|| "采样率溢出".to_string())?;
    let mut wav = Vec::with_capacity(44);
    wav.extend_from_slice(b"RIFF");
    wav.extend_from_slice(&riff_size.to_le_bytes());
    wav.extend_from_slice(b"WAVEfmt ");
    wav.extend_from_slice(&16u32.to_le_bytes());
    wav.extend_from_slice(&1u16.to_le_bytes());
    wav.extend_from_slice(&1u16.to_le_bytes());
    wav.extend_from_slice(&sample_rate.to_le_bytes());
    wav.extend_from_slice(&byte_rate.to_le_bytes());
    wav.extend_from_slice(&2u16.to_le_bytes());
    wav.extend_from_slice(&16u16.to_le_bytes());
    wav.extend_from_slice(b"data");
    wav.extend_from_slice(&data_bytes.to_le_bytes());
    Ok(wav)
}

/// 加载共享双语 trunk、音色 FiLM 适配器与 `mili-yomi-zh`，合成完成后立即释放。
pub fn synthesize_to_wav(
    trunk_path: &Path,
    film_path: &Path,
    yomi_path: &Path,
    text: &str,
) -> Result<Vec<u8>, String> {
    let clean = text.trim();
    if clean.is_empty() {
        return Err("播报文本为空".to_string());
    }
    if clean.chars().count() > MAX_TEXT_CHARS {
        return Err(format!("播报文本过长（上限 {MAX_TEXT_CHARS} 字）"));
    }

    let engine = ChibiEngine::from_mandarin_paths_with_film(
        trunk_path,
        film_path,
        Some(yomi_path),
    )
    .map_err(|e| format!("加载离线语音模型失败：{e}"))?;

    if !is_english_text(clean) {
        let params = SynthesisParams {
            voice: None,
            speed: CALIBRATED_SPEED_ZH,
            pitch_shift: 0.0,
            seed: 0,
        };
        return engine
            .synthesize_mandarin_wav(clean, params)
            .map_err(|e| format!("离线语音合成失败：{e}"));
    }

    // 英文：复用同一颗双语 trunk + 当前音色 FiLM；按 90 字符切句，逐句合成后拼接为单个 WAV。
    let frontend = en_frontend::EnFrontend::new();
    let sentences = frontend.frontend_sentences(clean, 90);
    let sample_rate = engine.sample_rate();
    let pause_bytes = ((sample_rate as usize) / 12) * 2; // 约 83 ms 静音
    let mut pcm = Vec::new();
    for sentence in &sentences {
        let has_pronounceable = sentence
            .symbols
            .iter()
            .any(|s| !s.starts_with('<') && !s.trim().is_empty());
        if !has_pronounceable {
            continue;
        }
        let pitch = english_pitch(&sentence.stress);
        let params = SynthesisParams {
            voice: None,
            speed: CALIBRATED_SPEED_EN,
            pitch_shift: 0.0,
            seed: 0,
        };
        let wav = engine
            .synthesize_layer1_wav(&sentence.symbols, &pitch, params)
            .map_err(|e| format!("英文离线语音合成失败：{e}"))?;
        if wav.len() < 44 || &wav[0..4] != b"RIFF" {
            return Err("英文离线语音返回了无效音频".to_string());
        }
        if !pcm.is_empty() {
            pcm.resize(pcm.len() + pause_bytes, 0);
        }
        pcm.extend_from_slice(&wav[44..]);
    }
    if pcm.is_empty() {
        return Err("没有可朗读的英文内容".to_string());
    }
    let mut wav = wav_header(sample_rate, pcm.len())?;
    wav.extend_from_slice(&pcm);
    Ok(wav)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn english_detection_keeps_chinese_and_mixed_text_on_chinese_frontend() {
        assert!(is_english_text("Good morning. Beijing today: cloudy."));
        assert!(!is_english_text("早上好，长沙今天多云，降水概率 60%。"));
        assert!(!is_english_text("Good morning，长沙今天多云。"));
        assert!(!is_english_text("60% 12℃"));
        assert!(!is_english_text("12345"));
    }

    #[test]
    fn english_stress_is_offset_into_bilingual_pitch_range() {
        assert_eq!(english_pitch(&[0, 1, 0, 2, 3, 0]), vec![0, 6, 0, 7, 8, 0]);
        assert_eq!(english_pitch(&[9]), vec![8]);
    }

    #[test]
    fn wav_header_is_standard_pcm16_mono() {
        let h = wav_header(24_000, 48_000).unwrap();
        assert_eq!(h.len(), 44);
        assert_eq!(&h[0..4], b"RIFF");
        assert_eq!(u32::from_le_bytes(h[4..8].try_into().unwrap()), 48_036);
        assert_eq!(u32::from_le_bytes(h[24..28].try_into().unwrap()), 24_000);
        assert_eq!(u32::from_le_bytes(h[40..44].try_into().unwrap()), 48_000);
    }
}
