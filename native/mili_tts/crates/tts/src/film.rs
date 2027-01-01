//! `FiLMVoiceAdapterV1` (`.film.gguf`, `mili_tts_film_v1`) runtime loader and primitives.
//!
//! Keeps the base trunk `Model` immutable while applying zero-initialized FiLM affine modulations,
//! optional low-rank bottleneck residuals, voice embedding deltas, head biases, and optional
//! per-voice phase-noise overrides.
use chibi_core::gguf::{Gguf, shape_text};
use chibi_core::integer::Matrix;
use chibi_core::weights::Weights;

use crate::config::Config;

pub const ARCH: &str = "mili_tts_film_v1";
pub const VERSION: u32 = 1;

/// Which trunk voice embedding(s) the adapter builds on before adding `token_voice_delta` and `frame_voice_delta`.
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum BaseVoice {
    Index(usize),
    Mean,
}

/// Validated metadata for a loaded `.film.gguf` v1 adapter.
#[derive(Clone, Debug, PartialEq)]
pub struct FilmMeta {
    pub name: String,
    pub voice_name: String,
    pub license: String,
    pub version: u32,
    pub weights: String,
    pub base_voice: BaseVoice,
    pub base_trunk_sha256: Option<String>,
    pub pytorch_trunk_sha256: Option<String>,
    pub phase_noise: Option<f32>,
    pub phase_noise_start_hz: Option<f32>,
    pub phase_noise_full_hz: Option<f32>,
    pub phase_noise_smooth: Option<usize>,
    pub encoder_rank: usize,
    pub prosody_rank: usize,
    pub acoustic_rank: usize,
    pub vocoder_rank: usize,
}

pub(crate) struct FilmAffine {
    scale: Vec<f32>,
    beta: Vec<f32>,
}

impl FilmAffine {
    fn from_gamma_beta(gamma: Vec<f32>, beta: Vec<f32>, name: &str) -> Result<Self, String> {
        let mut scale = Vec::with_capacity(gamma.len());
        for (i, g) in gamma.into_iter().enumerate() {
            let s = 1.0 + g;
            if !s.is_finite() {
                return Err(format!("{name}.gamma[{i}] produces non-finite scale {s}"));
            }
            scale.push(s);
        }
        Ok(Self { scale, beta })
    }

    pub(crate) fn apply_in_place(&self, x: &mut [f32]) {
        let dim = self.scale.len();
        debug_assert_eq!(x.len() % dim, 0);
        for row in x.chunks_exact_mut(dim) {
            for ((v, &s), &b) in row.iter_mut().zip(&self.scale).zip(&self.beta) {
                *v = *v * s + b;
            }
        }
    }

    pub(crate) fn apply_copy(&self, x: &[f32]) -> Vec<f32> {
        let mut out = x.to_vec();
        self.apply_in_place(&mut out);
        out
    }
}

pub(crate) struct LowRank<'a> {
    down: Matrix<'a>,
    up: Matrix<'a>,
    in_dim: usize,
    rank: usize,
    out_dim: usize,
}

impl<'a> LowRank<'a> {
    pub(crate) fn apply_add(&self, x: &[f32], rows: usize, dst: &mut [f32]) {
        let mid = self.down.apply(x, None, rows, self.in_dim, self.rank);
        let delta = self.up.apply(&mid, None, rows, self.rank, self.out_dim);
        debug_assert_eq!(dst.len(), delta.len());
        for (d, v) in dst.iter_mut().zip(&delta) {
            *d += *v;
        }
    }

    pub(crate) fn apply_residual(&self, x: &mut [f32], rows: usize) {
        let mid = self.down.apply(x, None, rows, self.in_dim, self.rank);
        let delta = self.up.apply(&mid, None, rows, self.rank, self.out_dim);
        debug_assert_eq!(x.len(), delta.len());
        for (d, v) in x.iter_mut().zip(&delta) {
            *d += *v;
        }
    }
}

/// A validated, hot-swappable `FiLMVoiceAdapterV1` ready to modulate a frozen trunk `Model`.
pub struct FilmAdapter<'a> {
    pub meta: FilmMeta,
    pub(crate) token_voice_delta: Vec<f32>,
    pub(crate) frame_voice_delta: Vec<f32>,
    pub(crate) encoder_films: Vec<FilmAffine>,
    pub(crate) encoder_lr: Option<Vec<LowRank<'a>>>,
    pub(crate) duration_film: FilmAffine,
    pub(crate) duration_bias: Vec<f32>,
    pub(crate) prosody_films: Vec<FilmAffine>,
    pub(crate) prosody_lr: Option<Vec<LowRank<'a>>>,
    pub(crate) prosody_out_film: FilmAffine,
    pub(crate) prosody_head_bias: Vec<f32>,
    pub(crate) prosody_proj_film: FilmAffine,
    pub(crate) acoustic_films: Vec<FilmAffine>,
    pub(crate) acoustic_lr: Option<Vec<LowRank<'a>>>,
    pub(crate) acoustic_out_film: FilmAffine,
    pub(crate) vocoder_in_film: FilmAffine,
    pub(crate) harmonic_lr: Option<LowRank<'a>>,
    pub(crate) harmonic_bias: Vec<f32>,
    pub(crate) noise_lr: Option<LowRank<'a>>,
    pub(crate) noise_bias: Vec<f32>,
}

/// Every tensor name declared by `.film.gguf` v1 for the given layer counts and low-rank ranks.
pub fn expected_tensors(
    encoder_layers: usize,
    prosody_layers: usize,
    acoustic_layers: usize,
    encoder_rank: usize,
    prosody_rank: usize,
    acoustic_rank: usize,
    vocoder_rank: usize,
) -> Vec<String> {
    let mut names = vec![
        "token_voice_delta".to_owned(),
        "frame_voice_delta".to_owned(),
        "duration_film.gamma".to_owned(),
        "duration_film.beta".to_owned(),
        "duration_bias".to_owned(),
        "prosody_out_film.gamma".to_owned(),
        "prosody_out_film.beta".to_owned(),
        "prosody_head_bias".to_owned(),
        "prosody_proj_film.gamma".to_owned(),
        "prosody_proj_film.beta".to_owned(),
        "acoustic_out_film.gamma".to_owned(),
        "acoustic_out_film.beta".to_owned(),
        "vocoder_in_film.gamma".to_owned(),
        "vocoder_in_film.beta".to_owned(),
        "harmonic_bias".to_owned(),
        "noise_bias".to_owned(),
    ];
    for (prefix, layers, rank) in [
        ("encoder", encoder_layers, encoder_rank),
        ("prosody", prosody_layers, prosody_rank),
        ("acoustic", acoustic_layers, acoustic_rank),
    ] {
        for k in 0..layers {
            names.push(format!("{prefix}_films.{k}.gamma"));
            names.push(format!("{prefix}_films.{k}.beta"));
            if rank > 0 {
                names.push(format!("{prefix}_lr.{k}.down.weight"));
                names.push(format!("{prefix}_lr.{k}.up.weight"));
            }
        }
    }
    if vocoder_rank > 0 {
        names.push("harmonic_lr.down.weight".to_owned());
        names.push("harmonic_lr.up.weight".to_owned());
        names.push("noise_lr.down.weight".to_owned());
        names.push("noise_lr.up.weight".to_owned());
    }
    names
}

fn require_non_empty(g: &Gguf, key: &str) -> Result<String, String> {
    let value = g.str(key)?.trim();
    if value.is_empty() {
        return Err(format!("key {key} must not be empty"));
    }
    Ok(value.to_owned())
}

fn optional_non_empty(g: &Gguf, key: &str) -> Result<Option<String>, String> {
    if !g.keys.contains_key(key) {
        return Ok(None);
    }
    let value = g.str(key)?.trim();
    if value.is_empty() {
        Ok(None)
    } else {
        Ok(Some(value.to_owned()))
    }
}

fn optional_non_negative_f32(g: &Gguf, key: &str) -> Result<Option<f32>, String> {
    if !g.keys.contains_key(key) {
        return Ok(None);
    }
    let value = g.f32(key)?;
    if !value.is_finite() || value < 0.0 {
        return Err(format!("key {key} must be finite and >= 0, got {value}"));
    }
    Ok(Some(value))
}

fn require_dim(g: &Gguf, key: &str, expected: usize) -> Result<usize, String> {
    let found = g.usize(key)?;
    if found != expected {
        return Err(format!("{key} is {found}, but trunk requires {expected}"));
    }
    Ok(found)
}

struct Loader<'g, 'a> {
    g: &'g Gguf<'a>,
}

impl<'a> Loader<'_, 'a> {
    fn vec1d(&self, name: &str, dim: usize) -> Result<Vec<f32>, String> {
        let t = self.g.tensor(name)?;
        if t.shape != [dim] {
            return Err(format!(
                "{name} has shape {}, expected {}",
                shape_text(&t.shape),
                shape_text(&[dim])
            ));
        }
        let values = match t.weights {
            Weights::F32(data) => data.to_vec(),
            Weights::F16(_) => {
                let mut out = vec![0f32; dim];
                t.weights.values(0, dim, &mut out);
                out
            }
            other => {
                return Err(format!(
                    "{name} is stored as {}; 1D FiLM tensors must be f32 or f16",
                    other.kind()
                ));
            }
        };
        for (i, &v) in values.iter().enumerate() {
            if !v.is_finite() {
                return Err(format!("{name}[{i}] is not finite: {v}"));
            }
        }
        Ok(values)
    }

    fn affine(&self, prefix: &str, dim: usize) -> Result<FilmAffine, String> {
        let gamma = self.vec1d(&format!("{prefix}.gamma"), dim)?;
        let beta = self.vec1d(&format!("{prefix}.beta"), dim)?;
        FilmAffine::from_gamma_beta(gamma, beta, prefix)
    }

    fn matrix(&self, name: &str, outputs: usize, inputs: usize) -> Result<Matrix<'a>, String> {
        let t = self
            .g
            .tensors
            .get(name)
            .ok_or_else(|| format!("the file has no tensor {name}"))?;
        if t.shape != [outputs, inputs] {
            return Err(format!(
                "{name} has shape {}, expected {}",
                shape_text(&t.shape),
                shape_text(&[outputs, inputs])
            ));
        }
        Ok(Matrix::new(t.weights, outputs, inputs))
    }

    fn low_rank(&self, prefix: &str, in_dim: usize, out_dim: usize, rank: usize) -> Result<LowRank<'a>, String> {
        Ok(LowRank {
            down: self.matrix(&format!("{prefix}.down.weight"), rank, in_dim)?,
            up: self.matrix(&format!("{prefix}.up.weight"), out_dim, rank)?,
            in_dim,
            rank,
            out_dim,
        })
    }

    fn stack_films(&self, prefix: &str, layers: usize, dim: usize) -> Result<Vec<FilmAffine>, String> {
        (0..layers).map(|k| self.affine(&format!("{prefix}.{k}"), dim)).collect()
    }

    fn stack_low_ranks(
        &self,
        prefix: &str,
        layers: usize,
        dim: usize,
        rank: usize,
    ) -> Result<Option<Vec<LowRank<'a>>>, String> {
        if rank == 0 {
            return Ok(None);
        }
        let lrs = (0..layers)
            .map(|k| self.low_rank(&format!("{prefix}.{k}"), dim, dim, rank))
            .collect::<Result<Vec<_>, String>>()?;
        Ok(Some(lrs))
    }
}

impl<'a> FilmAdapter<'a> {
    pub fn new(g: &Gguf<'a>, trunk: &Config) -> Result<Self, String> {
        let arch = g.str("general.architecture")?;
        if arch != ARCH {
            return Err(format!("the file is {arch}, not {ARCH}"));
        }
        let version = g.u32("film.version")?;
        if version != VERSION {
            return Err(format!(
                "the file has film.version {version}; this runtime reads version {VERSION}"
            ));
        }
        if g.keys.contains_key("general.type") {
            let kind = g.str("general.type")?;
            if kind != "adapter" {
                return Err(format!("general.type is {kind}, expected adapter"));
            }
        }
        let name = require_non_empty(g, "general.name")?;
        let license = require_non_empty(g, "general.license")?;
        let voice_name = require_non_empty(g, "film.voice_name")?;
        let weights = require_non_empty(g, "film.weights")?;
        if !matches!(weights.as_str(), "q8_0" | "f16" | "f32") {
            return Err(format!(
                "film.weights is {weights}; expected q8_0, f16, or f32"
            ));
        }

        let trunk_harmonic_out = trunk.cep_causal + trunk.cep_anti + trunk.hop / trunk.synth_hop;
        let trunk_noise_out = trunk.noise_cep + trunk.hop / trunk.noise_hop;

        let channels = require_dim(g, "film.channels", trunk.channels)?;
        let predictor_channels = require_dim(g, "film.predictor_channels", trunk.predictor)?;
        let encoder_layers = require_dim(g, "film.encoder_layers", trunk.encoder_layers)?;
        let prosody_layers = require_dim(g, "film.prosody_layers", trunk.prosody_layers)?;
        let acoustic_layers = require_dim(g, "film.acoustic_layers", trunk.acoustic_layers)?;
        let harmonic_out_dim = require_dim(g, "film.harmonic_out_dim", trunk_harmonic_out)?;
        let noise_out_dim = require_dim(g, "film.noise_out_dim", trunk_noise_out)?;

        let encoder_rank = g.usize("film.encoder_rank")?;
        let prosody_rank = g.usize("film.prosody_rank")?;
        let acoustic_rank = g.usize("film.acoustic_rank")?;
        let vocoder_rank = g.usize("film.vocoder_rank")?;

        let raw_base_voice = g.i32("film.base_voice_index")?;
        let base_voice = if raw_base_voice == -1 {
            if trunk.voices.is_empty() {
                return Err("trunk has no voices for film.base_voice_index = -1".to_owned());
            }
            BaseVoice::Mean
        } else if raw_base_voice >= 0 && (raw_base_voice as usize) < trunk.voices.len() {
            BaseVoice::Index(raw_base_voice as usize)
        } else {
            return Err(format!(
                "film.base_voice_index {raw_base_voice} is out of range (-1 or 0..{})",
                trunk.voices.len()
            ));
        };

        let base_trunk_sha256 = optional_non_empty(g, "film.base_trunk_sha256")?;
        let pytorch_trunk_sha256 = optional_non_empty(g, "film.pytorch_trunk_sha256")?;
        if let (Some(want), Some(have)) = (&base_trunk_sha256, &trunk.checkpoint_sha256)
            && want != have
        {
            return Err(format!(
                "film.base_trunk_sha256 ({want}) does not match trunk chibi.checkpoint.sha256 ({have})"
            ));
        }

        let phase_noise = optional_non_negative_f32(g, "film.phase_noise")?;
        let phase_noise_start_hz = optional_non_negative_f32(g, "film.phase_noise_start_hz")?;
        let phase_noise_full_hz = optional_non_negative_f32(g, "film.phase_noise_full_hz")?;
        let phase_noise_smooth = if g.keys.contains_key("film.phase_noise_smooth") {
            Some(g.usize("film.phase_noise_smooth")?)
        } else {
            None
        };
        if phase_noise_start_hz.is_some() || phase_noise_full_hz.is_some() {
            let eff_start = phase_noise_start_hz.unwrap_or(trunk.phase_start);
            let eff_full = phase_noise_full_hz.unwrap_or(trunk.phase_full);
            if !eff_start.is_finite() || !eff_full.is_finite() || eff_full <= eff_start {
                return Err(format!(
                    "effective phase_noise_full_hz ({eff_full}) must be > phase_noise_start_hz ({eff_start})"
                ));
            }
        }

        let expected = expected_tensors(
            encoder_layers,
            prosody_layers,
            acoustic_layers,
            encoder_rank,
            prosody_rank,
            acoustic_rank,
            vocoder_rank,
        );
        g.require_tensors(&expected)?;

        let loader = Loader { g };
        let token_voice_delta = loader.vec1d("token_voice_delta", channels)?;
        let frame_voice_delta = loader.vec1d("frame_voice_delta", channels)?;
        let encoder_films = loader.stack_films("encoder_films", encoder_layers, channels)?;
        let encoder_lr = loader.stack_low_ranks("encoder_lr", encoder_layers, channels, encoder_rank)?;
        let duration_film = loader.affine("duration_film", predictor_channels)?;
        let duration_bias = loader.vec1d("duration_bias", 2)?;
        let prosody_films = loader.stack_films("prosody_films", prosody_layers, channels)?;
        let prosody_lr = loader.stack_low_ranks("prosody_lr", prosody_layers, channels, prosody_rank)?;
        let prosody_out_film = loader.affine("prosody_out_film", channels)?;
        let prosody_head_bias = loader.vec1d("prosody_head_bias", 3)?;
        let prosody_proj_film = loader.affine("prosody_proj_film", channels)?;
        let acoustic_films = loader.stack_films("acoustic_films", acoustic_layers, channels)?;
        let acoustic_lr = loader.stack_low_ranks("acoustic_lr", acoustic_layers, channels, acoustic_rank)?;
        let acoustic_out_film = loader.affine("acoustic_out_film", channels)?;
        let vocoder_in_film = loader.affine("vocoder_in_film", channels)?;
        let harmonic_lr = if vocoder_rank > 0 {
            Some(loader.low_rank("harmonic_lr", channels, harmonic_out_dim, vocoder_rank)?)
        } else {
            None
        };
        let harmonic_bias = loader.vec1d("harmonic_bias", harmonic_out_dim)?;
        let noise_lr = if vocoder_rank > 0 {
            Some(loader.low_rank("noise_lr", channels, noise_out_dim, vocoder_rank)?)
        } else {
            None
        };
        let noise_bias = loader.vec1d("noise_bias", noise_out_dim)?;

        Ok(Self {
            meta: FilmMeta {
                name,
                voice_name,
                license,
                version,
                weights,
                base_voice,
                base_trunk_sha256,
                pytorch_trunk_sha256,
                phase_noise,
                phase_noise_start_hz,
                phase_noise_full_hz,
                phase_noise_smooth,
                encoder_rank,
                prosody_rank,
                acoustic_rank,
                vocoder_rank,
            },
            token_voice_delta,
            frame_voice_delta,
            encoder_films,
            encoder_lr,
            duration_film,
            duration_bias,
            prosody_films,
            prosody_lr,
            prosody_out_film,
            prosody_head_bias,
            prosody_proj_film,
            acoustic_films,
            acoustic_lr,
            acoustic_out_film,
            vocoder_in_film,
            harmonic_lr,
            harmonic_bias,
            noise_lr,
            noise_bias,
        })
    }
}

#[cfg(test)]
pub(crate) mod test_helpers {
    use chibi_core::gguf::{Gguf, Value};

    use crate::layout;

    const GGUF_TYPE_U32: u32 = 4;
    const GGUF_TYPE_I32: u32 = 5;
    const GGUF_TYPE_F32: u32 = 6;
    const GGUF_TYPE_STR: u32 = 8;
    const GGUF_TYPE_ARRAY: u32 = 9;

    pub const TENSOR_F32: u32 = 0;
    pub const TENSOR_F16: u32 = 1;
    pub const TENSOR_Q8_0: u32 = 8;
    const GGUF_VERSION: u32 = 3;

    pub struct GgufBuilder {
        kv: Vec<(String, Value)>,
        tensors: Vec<(String, Vec<usize>, u32, Vec<u8>)>,
    }

    impl GgufBuilder {
        pub fn new() -> Self {
            Self {
                kv: vec![("general.alignment".to_owned(), Value::U32(32))],
                tensors: Vec::new(),
            }
        }

        pub fn kv(&mut self, key: impl Into<String>, val: Value) -> &mut Self {
            let k = key.into();
            if let Some(slot) = self.kv.iter_mut().find(|(existing, _)| *existing == k) {
                slot.1 = val;
            } else {
                self.kv.push((k, val));
            }
            self
        }

        pub fn remove_kv(&mut self, key: &str) -> &mut Self {
            self.kv.retain(|(k, _)| k != key);
            self
        }

        pub fn tensor_f32(&mut self, name: impl Into<String>, shape: &[usize], data: &[f32]) -> &mut Self {
            let expected: usize = shape.iter().product();
            assert_eq!(data.len(), expected);
            let mut raw = Vec::with_capacity(data.len() * 4);
            for &v in data {
                raw.extend_from_slice(&v.to_le_bytes());
            }
            self.tensor_raw(name, shape, TENSOR_F32, raw)
        }

        pub fn tensor_f16(&mut self, name: impl Into<String>, shape: &[usize], data: &[f32]) -> &mut Self {
            let expected: usize = shape.iter().product();
            assert_eq!(data.len(), expected);
            let mut raw = Vec::with_capacity(data.len() * 2);
            for &v in data {
                raw.extend_from_slice(&f32_to_f16_bits(v).to_le_bytes());
            }
            self.tensor_raw(name, shape, TENSOR_F16, raw)
        }

        pub fn tensor_q8(&mut self, name: impl Into<String>, shape: &[usize], data: &[f32]) -> &mut Self {
            let expected: usize = shape.iter().product();
            assert_eq!(data.len(), expected);
            assert_eq!(expected % 32, 0);
            let mut raw = Vec::with_capacity((expected / 32) * 34);
            for block in data.chunks_exact(32) {
                let amax = block.iter().fold(0f32, |m, v| m.max(v.abs()));
                let d = amax / 127.0;
                let inv = if d > 0.0 { 1.0 / d } else { 0.0 };
                raw.extend_from_slice(&f32_to_f16_bits(d).to_le_bytes());
                for &v in block {
                    let q = (v * inv).round().clamp(-127.0, 127.0) as i8;
                    raw.push(q as u8);
                }
            }
            self.tensor_raw(name, shape, TENSOR_Q8_0, raw)
        }

        pub fn tensor_raw(&mut self, name: impl Into<String>, shape: &[usize], kind: u32, raw: Vec<u8>) -> &mut Self {
            let n = name.into();
            if let Some(slot) = self.tensors.iter_mut().find(|(existing, _, _, _)| *existing == n) {
                *slot = (n, shape.to_vec(), kind, raw);
            } else {
                self.tensors.push((n, shape.to_vec(), kind, raw));
            }
            self
        }

        pub fn remove_tensor(&mut self, name: &str) -> &mut Self {
            self.tensors.retain(|(n, _, _, _)| n != name);
            self
        }

        pub fn build(&self) -> Vec<u8> {
            let mut out = Vec::new();
            out.extend_from_slice(b"GGUF");
            out.extend_from_slice(&GGUF_VERSION.to_le_bytes());
            out.extend_from_slice(&(self.tensors.len() as u64).to_le_bytes());
            out.extend_from_slice(&(self.kv.len() as u64).to_le_bytes());

            for (k, v) in &self.kv {
                write_str(&mut out, k);
                write_val(&mut out, v);
            }

            let align = 32usize;
            let mut offset = 0usize;
            let mut offsets = Vec::with_capacity(self.tensors.len());
            for (_, _, _, raw) in &self.tensors {
                offset = offset.next_multiple_of(align);
                offsets.push(offset);
                offset += raw.len();
            }

            for ((name, shape, kind, _), &off) in self.tensors.iter().zip(&offsets) {
                write_str(&mut out, name);
                out.extend_from_slice(&(shape.len() as u32).to_le_bytes());
                // GGUF stores innermost dimension first (reversed from PyTorch order).
                for &d in shape.iter().rev() {
                    out.extend_from_slice(&(d as u64).to_le_bytes());
                }
                out.extend_from_slice(&kind.to_le_bytes());
                out.extend_from_slice(&(off as u64).to_le_bytes());
            }

            let data_start = out.len().next_multiple_of(align);
            out.resize(data_start, 0);
            for ((_, _, _, raw), &off) in self.tensors.iter().zip(&offsets) {
                let target = data_start + off;
                out.resize(target, 0);
                out.extend_from_slice(raw);
            }
            out
        }
    }

    fn write_str(out: &mut Vec<u8>, s: &str) {
        out.extend_from_slice(&(s.len() as u64).to_le_bytes());
        out.extend_from_slice(s.as_bytes());
    }

    fn val_kind(v: &Value) -> u32 {
        match v {
            Value::U32(_) => GGUF_TYPE_U32,
            Value::I32(_) => GGUF_TYPE_I32,
            Value::F32(_) => GGUF_TYPE_F32,
            Value::Str(_) => GGUF_TYPE_STR,
            Value::Array(_) => GGUF_TYPE_ARRAY,
            _ => panic!("unsupported test GGUF value type"),
        }
    }

    fn write_val_body(out: &mut Vec<u8>, v: &Value) {
        match v {
            Value::U32(x) => out.extend_from_slice(&x.to_le_bytes()),
            Value::I32(x) => out.extend_from_slice(&x.to_le_bytes()),
            Value::F32(x) => out.extend_from_slice(&x.to_le_bytes()),
            Value::Str(s) => write_str(out, s),
            Value::Array(items) => {
                let inner = items.first().map(val_kind).unwrap_or(GGUF_TYPE_U32);
                out.extend_from_slice(&inner.to_le_bytes());
                out.extend_from_slice(&(items.len() as u64).to_le_bytes());
                for item in items {
                    write_val_body(out, item);
                }
            }
            _ => panic!("unsupported test GGUF value type"),
        }
    }

    fn write_val(out: &mut Vec<u8>, v: &Value) {
        out.extend_from_slice(&val_kind(v).to_le_bytes());
        write_val_body(out, v);
    }

    pub fn f32_to_f16_bits(v: f32) -> u16 {
        let bits = v.to_bits();
        let sign = ((bits >> 16) & 0x8000) as u16;
        let exp = ((bits >> 23) & 0xff) as i32;
        let frac = bits & 0x7f_ffff;
        if exp == 255 {
            return sign | 0x7c00 | if frac != 0 { 0x0200 } else { 0 };
        }
        let unbiased = exp - 127;
        if unbiased < -14 {
            return sign;
        }
        if unbiased > 15 {
            return sign | 0x7c00;
        }
        let h_exp = ((unbiased + 15) as u16) << 10;
        let h_frac = ((frac + 0x1000) >> 13) as u16;
        sign | (h_exp + h_frac)
    }

    pub fn det_values(len: usize, seed: u64, scale: f32) -> Vec<f32> {
        let mut s = seed.wrapping_mul(0x9E37_79B9_7F4A_7C15) | 1;
        (0..len)
            .map(|_| {
                s ^= s << 13;
                s ^= s >> 7;
                s ^= s << 17;
                let u = ((s >> 40) as f32) / ((1u64 << 24) as f32) * 2.0 - 1.0;
                u * scale
            })
            .collect()
    }

    pub struct AlignedBuf(Vec<u32>, usize);

    impl AlignedBuf {
        pub fn from_bytes(bytes: &[u8]) -> Self {
            let words = bytes.len().div_ceil(4);
            let mut buf = vec![0u32; words.max(1)];
            unsafe {
                std::ptr::copy_nonoverlapping(bytes.as_ptr(), buf.as_mut_ptr().cast::<u8>(), bytes.len());
            }
            Self(buf, bytes.len())
        }

        pub fn as_bytes(&self) -> &[u8] {
            unsafe { std::slice::from_raw_parts(self.0.as_ptr().cast::<u8>(), self.1) }
        }

        pub fn read_gguf(&self) -> Result<Gguf<'_>, String> {
            chibi_core::gguf::read(self.as_bytes())
        }
    }

    pub fn build_tiny_trunk(checkpoint_sha256: Option<&str>) -> GgufBuilder {
        build_tiny_trunk_with_channels(16, checkpoint_sha256)
    }

    pub fn build_tiny_trunk_with_channels(c: usize, checkpoint_sha256: Option<&str>) -> GgufBuilder {
        let heads = 2usize;
        let ff = 32usize;
        let kernel = 3usize;
        let enc = 1usize;
        let pro = 1usize;
        let aco = 1usize;
        let pred = 16usize;
        let hop = 64usize;
        let synth_fft = 64usize;
        let synth_hop = 32usize;
        let noise_fft = 32usize;
        let noise_hop = 16usize;
        let cep_causal = 8usize;
        let cep_anti = 4usize;
        let noise_cep = 8usize;
        let h_out = cep_causal + cep_anti + hop / synth_hop;
        let n_out = noise_cep + hop / noise_hop;

        let symbols: Vec<&str> = [
            "<pad>", "<bos>", "<eos>", "<sp>", "#1", "#2", ",", ".", "?", "!", "—", "…",
            "a", "o", "e", "i", "u", "ü",
            "ai", "ei", "ao", "ou",
            "ia", "ie", "iao", "iu",
            "ua", "uo", "uai", "ui",
            "üe",
            "an", "en", "ang", "eng", "ong",
            "ian", "in", "iang", "ing", "iong",
            "uan", "un", "uang", "ueng",
            "üan", "ün",
            "er", "ir", "iz",
            "n", "h",
        ]
        .to_vec();
        let n_sym = symbols.len();
        let pitch_values = 6usize;
        let voices = ["voice_a", "voice_b"];

        let mut b = GgufBuilder::new();
        b.kv("general.architecture", Value::Str(layout::ARCH.to_owned()));
        b.kv("chibi.layout", Value::U32(layout::LAYOUT));
        if let Some(sha) = checkpoint_sha256 {
            b.kv("chibi.checkpoint.sha256", Value::Str(sha.to_owned()));
        }
        for (k, v) in [
            ("channels", Value::U32(c as u32)),
            ("heads", Value::U32(heads as u32)),
            ("feedforward", Value::U32(ff as u32)),
            ("kernel", Value::U32(kernel as u32)),
            ("encoder_layers", Value::U32(enc as u32)),
            ("prosody_layers", Value::U32(pro as u32)),
            ("acoustic_layers", Value::U32(aco as u32)),
            ("predictor_channels", Value::U32(pred as u32)),
            ("hop", Value::U32(hop as u32)),
            ("sample_rate", Value::U32(24_000)),
            ("synth_fft", Value::U32(synth_fft as u32)),
            ("synth_hop", Value::U32(synth_hop as u32)),
            ("noise_fft", Value::U32(noise_fft as u32)),
            ("noise_hop", Value::U32(noise_hop as u32)),
            ("cep_causal", Value::U32(cep_causal as u32)),
            ("cep_anti", Value::U32(cep_anti as u32)),
            ("noise_cep", Value::U32(noise_cep as u32)),
            ("harmonic_limit", Value::F32(0.47)),
            ("f0_min", Value::F32(50.0)),
            ("f0_max", Value::F32(1100.0)),
            ("pitch_reference_hz", Value::F32(200.0)),
            ("max_tokens", Value::U32(64)),
            ("max_frames", Value::U32(512)),
            ("input.layout", Value::Str(layout::LAYOUT_ZH_L1_1.to_owned())),
            ("input.devoice", Value::Str(layout::DEVOICE_NONE.to_owned())),
            (
                "input.symbols",
                Value::Array(symbols.iter().map(|s| Value::Str((*s).to_owned())).collect()),
            ),
            ("input.pitch_values", Value::U32(pitch_values as u32)),
            (
                "voices",
                Value::Array(voices.iter().map(|s| Value::Str((*s).to_owned())).collect()),
            ),
            (
                "phase_noise",
                Value::Array(vec![Value::F32(0.6), Value::F32(0.8)]),
            ),
            ("phase_noise_smooth", Value::U32(2)),
            ("phase_noise_start", Value::F32(500.0)),
            ("phase_noise_full", Value::F32(2000.0)),
        ] {
            b.kv(layout::key(k), v);
        }

        let mut seed = 100u64;
        let mut next = |len: usize, scale: f32| {
            seed += 1;
            det_values(len, seed, scale)
        };

        b.tensor_f32("tokens.weight", &[n_sym, c], &next(n_sym * c, 0.2));
        b.tensor_f32("stress.weight", &[pitch_values, c], &next(pitch_values * c, 0.1));
        b.tensor_f32("voices.weight", &[voices.len(), c], &next(voices.len() * c, 0.25));
        b.tensor_f32("frame_voices.weight", &[voices.len(), c], &next(voices.len() * c, 0.25));

        let add_linear = |b: &mut GgufBuilder, name: &str, out_d: usize, in_d: usize, next: &mut dyn FnMut(usize, f32) -> Vec<f32>| {
            b.tensor_f32(format!("{name}.weight"), &[out_d, in_d], &next(out_d * in_d, 0.1));
            b.tensor_f32(format!("{name}.bias"), &[out_d], &next(out_d, 0.05));
        };
        let add_norm = |b: &mut GgufBuilder, name: &str, dim: usize| {
            b.tensor_f32(format!("{name}.weight"), &[dim], &vec![1.0; dim]);
            b.tensor_f32(format!("{name}.bias"), &[dim], &vec![0.0; dim]);
        };

        add_linear(&mut b, "duration.conv1", pred, 3 * c, &mut next);
        add_norm(&mut b, "duration.norm1", pred);
        add_linear(&mut b, "duration.conv2", pred, 3 * pred, &mut next);
        add_norm(&mut b, "duration.norm2", pred);
        b.tensor_f32("duration.out.weight", &[2, pred], &next(2 * pred, 0.05));
        b.tensor_f32("duration.out.bias", &[2], &[1.5, 0.5]);

        add_linear(&mut b, "frame_position", c, 3, &mut next);
        add_linear(&mut b, "prosody_head", 3, c, &mut next);
        add_linear(&mut b, "prosody_projection", c, 3, &mut next);
        add_linear(&mut b, "vocoder.harmonic", h_out, c, &mut next);
        add_linear(&mut b, "vocoder.noise", n_out, c, &mut next);

        for (stack, layers) in [("encoder", enc), ("prosody_stack", pro), ("acoustic_stack", aco)] {
            add_norm(&mut b, &format!("{stack}.norm"), c);
            for k in 0..layers {
                let at = format!("{stack}.blocks.{k}");
                add_norm(&mut b, &format!("{at}.norm1"), c);
                add_linear(&mut b, &format!("{at}.attention.qkv"), 3 * c, c, &mut next);
                add_linear(&mut b, &format!("{at}.attention.out"), c, c, &mut next);
                add_norm(&mut b, &format!("{at}.norm2"), c);
                b.tensor_f32(format!("{at}.depthwise.weight"), &[c, kernel], &next(c * kernel, 0.1));
                b.tensor_f32(format!("{at}.depthwise.bias"), &[c], &next(c, 0.05));
                add_linear(&mut b, &format!("{at}.expand"), ff, c, &mut next);
                add_linear(&mut b, &format!("{at}.project"), c, ff, &mut next);
            }
        }
        b
    }

    #[allow(clippy::too_many_arguments)]
    pub fn build_tiny_film(
        voice_name: &str,
        base_voice_index: i32,
        ranks: (usize, usize, usize, usize),
        zero_init: bool,
        use_f16_1d: bool,
        use_q8_2d: bool,
        seed_offset: u64,
    ) -> GgufBuilder {
        build_tiny_film_with_channels(16, voice_name, base_voice_index, ranks, zero_init, use_f16_1d, use_q8_2d, seed_offset)
    }

    #[allow(clippy::too_many_arguments)]
    pub fn build_tiny_film_with_channels(
        c: usize,
        voice_name: &str,
        base_voice_index: i32,
        ranks: (usize, usize, usize, usize),
        zero_init: bool,
        use_f16_1d: bool,
        use_q8_2d: bool,
        seed_offset: u64,
    ) -> GgufBuilder {
        let (p, enc, pro, aco, h_out, n_out) = (16usize, 1usize, 1usize, 1usize, 14usize, 12usize);
        let (re, rp, ra, rv) = ranks;
        let mut b = GgufBuilder::new();
        b.kv("general.architecture", Value::Str(super::ARCH.to_owned()));
        b.kv("general.type", Value::Str("adapter".to_owned()));
        b.kv("general.name", Value::Str(format!("test-{voice_name}")));
        b.kv("general.version", Value::Str("1".to_owned()));
        b.kv("general.license", Value::Str("Apache-2.0".to_owned()));
        b.kv("general.file_type", Value::U32(if use_q8_2d { 7 } else if use_f16_1d { 1 } else { 0 }));
        b.kv("film.version", Value::U32(super::VERSION));
        b.kv("film.weights", Value::Str(if use_q8_2d { "q8_0" } else if use_f16_1d { "f16" } else { "f32" }.to_owned()));
        b.kv("film.voice_name", Value::Str(voice_name.to_owned()));
        b.kv("film.channels", Value::U32(c as u32));
        b.kv("film.predictor_channels", Value::U32(p as u32));
        b.kv("film.encoder_layers", Value::U32(enc as u32));
        b.kv("film.prosody_layers", Value::U32(pro as u32));
        b.kv("film.acoustic_layers", Value::U32(aco as u32));
        b.kv("film.harmonic_out_dim", Value::U32(h_out as u32));
        b.kv("film.noise_out_dim", Value::U32(n_out as u32));
        b.kv("film.encoder_rank", Value::U32(re as u32));
        b.kv("film.prosody_rank", Value::U32(rp as u32));
        b.kv("film.acoustic_rank", Value::U32(ra as u32));
        b.kv("film.vocoder_rank", Value::U32(rv as u32));
        b.kv("film.base_voice_index", Value::I32(base_voice_index));

        let mut seed = 500 + seed_offset;
        let mut vals = |len: usize, force_zero: bool, scale: f32| -> Vec<f32> {
            seed += 1;
            if force_zero {
                vec![0.0; len]
            } else {
                det_values(len, seed, scale)
            }
        };

        let add_1d = |b: &mut GgufBuilder, name: &str, dim: usize, data: &[f32]| {
            if use_f16_1d {
                b.tensor_f16(name, &[dim], data);
            } else {
                b.tensor_f32(name, &[dim], data);
            }
        };
        let add_2d = |b: &mut GgufBuilder, name: &str, out_d: usize, in_d: usize, data: &[f32]| {
            if use_q8_2d && (out_d * in_d).is_multiple_of(32) {
                b.tensor_q8(name, &[out_d, in_d], data);
            } else if use_q8_2d || use_f16_1d {
                b.tensor_f16(name, &[out_d, in_d], data);
            } else {
                b.tensor_f32(name, &[out_d, in_d], data);
            }
        };

        add_1d(&mut b, "token_voice_delta", c, &vals(c, zero_init, 0.15));
        add_1d(&mut b, "frame_voice_delta", c, &vals(c, zero_init, 0.15));
        for k in 0..enc {
            add_1d(&mut b, &format!("encoder_films.{k}.gamma"), c, &vals(c, zero_init, 0.1));
            add_1d(&mut b, &format!("encoder_films.{k}.beta"), c, &vals(c, zero_init, 0.1));
            if re > 0 {
                add_2d(&mut b, &format!("encoder_lr.{k}.down.weight"), re, c, &vals(re * c, false, 0.1));
                add_2d(&mut b, &format!("encoder_lr.{k}.up.weight"), c, re, &vals(c * re, zero_init, 0.1));
            }
        }
        add_1d(&mut b, "duration_film.gamma", p, &vals(p, zero_init, 0.1));
        add_1d(&mut b, "duration_film.beta", p, &vals(p, zero_init, 0.1));
        add_1d(&mut b, "duration_bias", 2, &vals(2, zero_init, 0.1));
        for k in 0..pro {
            add_1d(&mut b, &format!("prosody_films.{k}.gamma"), c, &vals(c, zero_init, 0.1));
            add_1d(&mut b, &format!("prosody_films.{k}.beta"), c, &vals(c, zero_init, 0.1));
            if rp > 0 {
                add_2d(&mut b, &format!("prosody_lr.{k}.down.weight"), rp, c, &vals(rp * c, false, 0.1));
                add_2d(&mut b, &format!("prosody_lr.{k}.up.weight"), c, rp, &vals(c * rp, zero_init, 0.1));
            }
        }
        add_1d(&mut b, "prosody_out_film.gamma", c, &vals(c, zero_init, 0.1));
        add_1d(&mut b, "prosody_out_film.beta", c, &vals(c, zero_init, 0.1));
        add_1d(&mut b, "prosody_head_bias", 3, &vals(3, zero_init, 0.15));
        add_1d(&mut b, "prosody_proj_film.gamma", c, &vals(c, zero_init, 0.1));
        add_1d(&mut b, "prosody_proj_film.beta", c, &vals(c, zero_init, 0.1));
        for k in 0..aco {
            add_1d(&mut b, &format!("acoustic_films.{k}.gamma"), c, &vals(c, zero_init, 0.1));
            add_1d(&mut b, &format!("acoustic_films.{k}.beta"), c, &vals(c, zero_init, 0.1));
            if ra > 0 {
                add_2d(&mut b, &format!("acoustic_lr.{k}.down.weight"), ra, c, &vals(ra * c, false, 0.1));
                add_2d(&mut b, &format!("acoustic_lr.{k}.up.weight"), c, ra, &vals(c * ra, zero_init, 0.1));
            }
        }
        add_1d(&mut b, "acoustic_out_film.gamma", c, &vals(c, zero_init, 0.1));
        add_1d(&mut b, "acoustic_out_film.beta", c, &vals(c, zero_init, 0.1));
        add_1d(&mut b, "vocoder_in_film.gamma", c, &vals(c, zero_init, 0.1));
        add_1d(&mut b, "vocoder_in_film.beta", c, &vals(c, zero_init, 0.1));
        if rv > 0 {
            add_2d(&mut b, "harmonic_lr.down.weight", rv, c, &vals(rv * c, false, 0.1));
            add_2d(&mut b, "harmonic_lr.up.weight", h_out, rv, &vals(h_out * rv, zero_init, 0.1));
            add_2d(&mut b, "noise_lr.down.weight", rv, c, &vals(rv * c, false, 0.1));
            add_2d(&mut b, "noise_lr.up.weight", n_out, rv, &vals(n_out * rv, zero_init, 0.1));
        }
        add_1d(&mut b, "harmonic_bias", h_out, &vals(h_out, zero_init, 0.05));
        add_1d(&mut b, "noise_bias", n_out, &vals(n_out, zero_init, 0.05));
        b
    }
}

#[cfg(test)]
mod tests {
    use chibi_core::gguf::Value;

    use super::test_helpers::{AlignedBuf, build_tiny_film, build_tiny_trunk};
    use super::*;
    use crate::model::{Model, Options};

    fn max_abs_diff(a: &[f32], b: &[f32]) -> f32 {
        assert_eq!(a.len(), b.len());
        a.iter().zip(b).fold(0.0f32, |m, (x, y)| m.max((x - y).abs()))
    }

    #[test]
    fn zero_init_adapter_is_bit_exact_with_bare_trunk_across_all_stages() {
        let trunk_buf = AlignedBuf::from_bytes(&build_tiny_trunk(Some("deadbeef")).build());
        let trunk_gguf = trunk_buf.read_gguf().expect("trunk gguf");
        let model = Model::new(&trunk_gguf).expect("trunk model");

        for (ranks, use_f16_1d, use_q8_2d) in [
            ((4, 4, 4, 4), false, false),
            ((4, 4, 4, 4), true, true),
            ((0, 0, 0, 0), false, false),
        ] {
            let mut fb = build_tiny_film("zero_voice", 1, ranks, true, use_f16_1d, use_q8_2d, 0);
            fb.kv("film.base_trunk_sha256", Value::Str("deadbeef".to_owned()));
            let film_buf = AlignedBuf::from_bytes(&fb.build());
            let film_gguf = film_buf.read_gguf().expect("film gguf");
            let adapter = FilmAdapter::new(&film_gguf, &model.config).expect("film adapter");
            assert_eq!(adapter.meta.base_voice, BaseVoice::Index(1));

            let ids = [1, 50, 12, 51, 20, 2];
            let stress = [0, 1, 1, 3, 3, 0];
            let bare_opts = Options { voice: 1, speed: 1.0, pitch_shift: 0.0, pitch_range: 1.0, seed: 7 };
            let film_opts = Options { voice: 0, speed: 1.0, pitch_shift: 0.0, pitch_range: 1.0, seed: 7 };

            let (bare_out, bare_st) = model.stages(&ids, &stress, &bare_opts, None, None, None).expect("bare");
            let (film_out, film_st) = model.stages_with_film(&ids, &stress, &film_opts, Some(&adapter), None, None, None).expect("film");

            assert_eq!(bare_out.durations, film_out.durations);
            assert_eq!(max_abs_diff(&bare_st.hidden, &film_st.hidden), 0.0);
            assert_eq!(max_abs_diff(&bare_st.predicted, &film_st.predicted), 0.0);
            assert_eq!(max_abs_diff(&bare_st.prosody, &film_st.prosody), 0.0);
            assert_eq!(max_abs_diff(&bare_st.acoustic, &film_st.acoustic), 0.0);
            assert_eq!(max_abs_diff(&bare_out.f0, &film_out.f0), 0.0);
            assert_eq!(max_abs_diff(&bare_out.audio, &film_out.audio), 0.0);
        }
    }

    #[test]
    fn nonzero_adapter_modulates_outputs_and_mean_base_voice_works() {
        let trunk_buf = AlignedBuf::from_bytes(&build_tiny_trunk(None).build());
        let trunk_gguf = trunk_buf.read_gguf().unwrap();
        let model = Model::new(&trunk_gguf).unwrap();

        let film_a_buf = AlignedBuf::from_bytes(&build_tiny_film("voice_film_a", 0, (4, 4, 4, 4), false, false, true, 1).build());
        let film_b_buf = AlignedBuf::from_bytes(&build_tiny_film("voice_film_mean", -1, (0, 4, 4, 4), false, true, false, 2).build());
        let adapter_a = FilmAdapter::new(&film_a_buf.read_gguf().unwrap(), &model.config).unwrap();
        let adapter_b = FilmAdapter::new(&film_b_buf.read_gguf().unwrap(), &model.config).unwrap();
        assert_eq!(adapter_b.meta.base_voice, BaseVoice::Mean);

        let ids = [1, 50, 12, 51, 20, 2];
        let stress = [0, 1, 1, 3, 3, 0];
        let opts = Options { voice: 0, speed: 1.0, pitch_shift: 0.0, pitch_range: 1.0, seed: 11 };

        let (bare, bare_st) = model.stages(&ids, &stress, &opts, None, None, None).unwrap();
        let (out_a, st_a) = model.stages_with_film(&ids, &stress, &opts, Some(&adapter_a), None, None, Some(&bare.durations)).unwrap();
        let (out_b, st_b) = model.stages_with_film(&ids, &stress, &opts, Some(&adapter_b), None, None, Some(&bare.durations)).unwrap();

        assert!(max_abs_diff(&bare_st.hidden, &st_a.hidden) > 1e-3);
        assert!(max_abs_diff(&bare_st.acoustic, &st_a.acoustic) > 1e-3);
        assert!(max_abs_diff(&bare.audio, &out_a.audio) > 1e-4);
        assert!(max_abs_diff(&out_a.audio, &out_b.audio) > 1e-4);
        assert!(max_abs_diff(&st_a.prosody, &st_b.prosody) > 1e-3);
    }

    #[test]
    fn phase_noise_zero_override_disables_phase_noise_deterministically() {
        let trunk_buf = AlignedBuf::from_bytes(&build_tiny_trunk(None).build());
        let trunk_gguf = trunk_buf.read_gguf().unwrap();
        let model = Model::new(&trunk_gguf).unwrap();

        let mut fb_zero_pn = build_tiny_film("no_pn", 0, (0, 0, 0, 0), true, false, false, 0);
        fb_zero_pn.kv("film.phase_noise", Value::F32(0.0));
        let buf_zero_pn = AlignedBuf::from_bytes(&fb_zero_pn.build());
        let adapter_zero_pn = FilmAdapter::new(&buf_zero_pn.read_gguf().unwrap(), &model.config).unwrap();

        let mut fb_high_pn = build_tiny_film("high_pn", 0, (0, 0, 0, 0), true, false, false, 0);
        fb_high_pn.kv("film.phase_noise", Value::F32(1.2));
        fb_high_pn.kv("film.phase_noise_start_hz", Value::F32(300.0));
        fb_high_pn.kv("film.phase_noise_full_hz", Value::F32(1500.0));
        fb_high_pn.kv("film.phase_noise_smooth", Value::U32(3));
        let buf_high_pn = AlignedBuf::from_bytes(&fb_high_pn.build());
        let adapter_high_pn = FilmAdapter::new(&buf_high_pn.read_gguf().unwrap(), &model.config).unwrap();

        let ids = [1, 50, 12, 51, 20, 2];
        let stress = [0, 1, 1, 3, 3, 0];
        let opts = Options { voice: 0, speed: 1.0, pitch_shift: 0.0, pitch_range: 1.0, seed: 42 };
        let fixed_noise = vec![0.0f32; 512 * 64];

        let pw_a = vec![1.0f32; 4096 * 64];
        let pw_b = vec![-2.5f32; 4096 * 64];
        let out_a = model.synthesize_with_film::<String>(&ids, &stress, &opts, Some(&adapter_zero_pn), Some(&fixed_noise), Some(&pw_a), Ok).unwrap();
        let out_b = model.synthesize_with_film::<String>(&ids, &stress, &opts, Some(&adapter_zero_pn), Some(&fixed_noise), Some(&pw_b), Ok).unwrap();
        assert_eq!(max_abs_diff(&out_a.audio, &out_b.audio), 0.0);

        let out_pn = model.synthesize_with_film::<String>(&ids, &stress, &opts, Some(&adapter_high_pn), Some(&fixed_noise), Some(&pw_a), Ok).unwrap();
        assert!(max_abs_diff(&out_a.audio, &out_pn.audio) > 1e-4);
    }

    #[test]
    fn validation_rejects_every_malformed_adapter() {
        let trunk_buf = AlignedBuf::from_bytes(&build_tiny_trunk(Some("abc123")).build());
        let trunk_gguf = trunk_buf.read_gguf().unwrap();
        let model = Model::new(&trunk_gguf).unwrap();
        let cfg = &model.config;

        let check_err = |b: super::test_helpers::GgufBuilder, needle: &str| {
            let buf = AlignedBuf::from_bytes(&b.build());
            let g = buf.read_gguf().expect("gguf syntax should be valid");
            let err = match FilmAdapter::new(&g, cfg) {
                Ok(_) => panic!("expected error containing {needle:?}"),
                Err(e) => e,
            };
            assert!(err.contains(needle), "expected {needle:?} in error {err:?}");
        };

        let mut b = build_tiny_film("v", 0, (4, 4, 4, 4), true, false, false, 0);
        b.kv("general.architecture", Value::Str("chibi-tts".to_owned()));
        check_err(b, "mili_tts_film_v1");

        let mut b = build_tiny_film("v", 0, (4, 4, 4, 4), true, false, false, 0);
        b.kv("film.version", Value::U32(2));
        check_err(b, "version");

        let mut b = build_tiny_film("v", 0, (4, 4, 4, 4), true, false, false, 0);
        b.remove_kv("general.license");
        check_err(b, "general.license");

        let mut b = build_tiny_film("v", 0, (4, 4, 4, 4), true, false, false, 0);
        b.kv("general.license", Value::Str("   ".to_owned()));
        check_err(b, "general.license");

        let mut b = build_tiny_film("v", 0, (4, 4, 4, 4), true, false, false, 0);
        b.kv("film.channels", Value::U32(32));
        check_err(b, "film.channels");

        let mut b = build_tiny_film("v", 0, (4, 4, 4, 4), true, false, false, 0);
        b.kv("film.encoder_layers", Value::U32(4));
        check_err(b, "film.encoder_layers");

        let mut b = build_tiny_film("v", 0, (4, 4, 4, 4), true, false, false, 0);
        b.kv("film.harmonic_out_dim", Value::U32(99));
        check_err(b, "film.harmonic_out_dim");

        let b = build_tiny_film("v", -2, (4, 4, 4, 4), true, false, false, 0);
        check_err(b, "base_voice_index");

        let b = build_tiny_film("v", 2, (4, 4, 4, 4), true, false, false, 0);
        check_err(b, "base_voice_index");

        let mut b = build_tiny_film("v", 0, (4, 4, 4, 4), true, false, false, 0);
        b.kv("film.base_trunk_sha256", Value::Str("wrong_sha".to_owned()));
        check_err(b, "base_trunk_sha256");

        let mut b = build_tiny_film("v", 0, (4, 4, 4, 4), true, false, false, 0);
        b.remove_tensor("harmonic_bias");
        check_err(b, "harmonic_bias");

        let mut b = build_tiny_film("v", 0, (4, 4, 4, 4), true, false, false, 0);
        b.tensor_f32("unexpected.weight", &[4], &[0.0; 4]);
        check_err(b, "unexpected.weight");

        let mut b = build_tiny_film("v", 0, (4, 4, 4, 4), true, false, false, 0);
        b.tensor_f32("harmonic_bias", &[10], &[0.0; 10]);
        check_err(b, "shape");

        let mut b = build_tiny_film("v", 0, (4, 4, 4, 4), true, false, false, 0);
        b.tensor_f32("duration_bias", &[2], &[0.0, f32::NAN]);
        check_err(b, "not finite");

        let trunk32_buf = AlignedBuf::from_bytes(&super::test_helpers::build_tiny_trunk_with_channels(32, None).build());
        let trunk32_model = Model::new(&trunk32_buf.read_gguf().unwrap()).unwrap();
        let mut b32 = super::test_helpers::build_tiny_film_with_channels(32, "v32", 0, (0, 0, 0, 0), true, false, false, 0);
        b32.tensor_q8("token_voice_delta", &[32], &[0.0; 32]);
        let b32_buf = AlignedBuf::from_bytes(&b32.build());
        let q8_err = match FilmAdapter::new(&b32_buf.read_gguf().unwrap(), &trunk32_model.config) {
            Ok(_) => panic!("expected Q8_0 1D tensor to be rejected"),
            Err(e) => e,
        };
        assert!(q8_err.contains("f32 or f16"), "unexpected error: {q8_err}");

        let mut b = build_tiny_film("v", 0, (4, 4, 4, 4), true, false, false, 0);
        b.kv("film.phase_noise", Value::F32(-0.1));
        check_err(b, "phase_noise");

        let mut b = build_tiny_film("v", 0, (4, 4, 4, 4), true, false, false, 0);
        b.kv("film.phase_noise_start_hz", Value::F32(2500.0));
        check_err(b, "phase_noise_full_hz");

        let raw = build_tiny_film("v", 0, (4, 4, 4, 4), true, false, false, 0).build();
        assert!(AlignedBuf::from_bytes(&raw[..raw.len() / 2]).read_gguf().is_err());
    }
}
