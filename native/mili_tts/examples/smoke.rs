//! 主机端冒烟工具（不参与 APK 构建）：
//! cargo run --release --example smoke -- <trunk.gguf> <film.gguf> <yomi.gguf> <text> <out.wav>

use std::env;
use std::fs;
use std::path::Path;
use std::time::Instant;

fn main() {
    let args: Vec<String> = env::args().collect();
    if args.len() < 6 {
        eprintln!("usage: smoke <trunk.gguf> <film.film.gguf> <yomi.gguf> <text> <out.wav>");
        std::process::exit(2);
    }
    let start = Instant::now();
    let wav = mili_tts::synth::synthesize_to_wav(
        Path::new(&args[1]),
        Path::new(&args[2]),
        Path::new(&args[3]),
        &args[4],
    )
    .expect("synthesize");
    fs::write(&args[5], &wav).expect("write wav");
    eprintln!("wrote {} bytes in {:?}", wav.len(), start.elapsed());
}
