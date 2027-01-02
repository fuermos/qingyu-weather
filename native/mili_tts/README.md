# mili-tts Android / Windows 内置引擎（晴屿天气）

这是把 [kevinzhow/mili-tts](https://github.com/kevinzhow/mili-tts) v0.3.1 接入晴屿天气的 Rust 原生工程：

- Android：产物 `libmili_tts.so`，`src/jni_bridge.rs` 通过 JNI 供 `com.qingyu.weather.tts.MiliTtsNative` 调用；
- Windows：产物 `mili_tts.dll`（x86_64），`src/capi.rs` 导出 C ABI `mili_tts_synthesize_wav` / `mili_tts_free_buffer` / `mili_tts_free_string`，由 `desktop/windows/VoiceTts.cs` 通过 P/Invoke 调用，随单文件 exe 内嵌。

两端共用 `src/synth.rs` 的 `synthesize_to_wav`（中文与英文、三种 FiLM 音色）。

- 上游 `mili-tts`：固定提交 `72c36fb7873e4e01b6928cb77bc3e277a4cde4f3`（Apache-2.0），仅用于参考模型格式、前端与合成流程。
- 推理引擎骨架、`crates/`、`zh_frontend/`、`en_frontend/` 来自 `kevinzhow/chibi_tts_flutter`（Apache-2.0，详见各 `NOTICE` / `LICENSE` 文件），已裁剪掉 tests/tools/bin，仅保留库代码与必要数据；内嵌组件（jieba-rs、pinyin-data、OpenCC、cmudict 等）按各自许可保留署名。
- `src/synth.rs`、`src/jni_bridge.rs`、`src/capi.rs` 为晴屿天气新增：使用 v0.3.1 **双语共享 trunk** + 三个 **FiLM 音色适配器**（`suqing` / `linxi` / `luchuan`）+ `mili-yomi-zh` 多音字模型。中文与英文走同一颗 trunk，英文通过 `en_frontend` 生成 symbol/stress 后映射到双语音高。每次调用内加载、合成完即释放，不在进程中常驻几十 MiB 模型内存。

## 模型文件

已打包进 `app/src/main/assets/mili_tts/`（来源 <https://huggingface.co/kevinzhow/mili-tts/tree/v0.3.1>），文件规格与 SHA-256 固定在 `app/src/main/java/com/qingyu/weather/tts/MiliTtsModels.kt`：

| 文件 | 大小 |
| --- | ---: |
| `mili-tts-zh-en-v0.3.0-trunk-pn1p0-q8_0.gguf` | 5,067,648 B |
| `mili-yomi-zh-q8_0.gguf` | 3,003,648 B |
| `mili-tts-zh-en-v0.3.0-suqing-pn1p0-q8_0.film.gguf` | 128,992 B |
| `mili-tts-zh-en-v0.3.0-linxi-pn1p0-q8_0.film.gguf` | 128,992 B |
| `mili-tts-zh-en-v0.3.0-luchuan-pn1p0-q8_0.film.gguf` | 128,992 B |

官方中文音色名：苏晴（女声）、林溪（女声）、陆川（男声）。

## 构建

环境：PowerShell 7、Android NDK r27c、Rust 1.97.1 独立工具链（需安装 targets `aarch64-linux-android`、`armv7-linux-androideabi`、`x86_64-linux-android`）。

```powershell
# 在仓库根目录
$env:Path = "D:\dev\rust-standalone\toolchain\bin;$env:Path"
$env:CARGO_HOME = "D:\dev\cargo-home"
pwsh -File native\mili_tts\build-android.ps1
```

脚本会为 `arm64-v8a`、`x86_64`（16 KB 页对齐）与 `armeabi-v7a` 构建 `libmili_tts.so`，并复制到 `app/src/main/jniLibs/<abi>/`。产物约 4.8–5.7 MB/ABI，已 strip 符号。

Windows 桌面端原生库（x86_64-pc-windows-msvc）：

```powershell
# 在 native/mili_tts 目录
$env:Path = "D:\dev\rust-standalone\toolchain\bin;$env:Path"
$env:CARGO_HOME = "D:\dev\cargo-home"
cargo build --release --locked --target x86_64-pc-windows-msvc --lib
# 产物：target\x86_64-pc-windows-msvc\release\mili_tts.dll（约 5.4 MB）
```

`desktop/windows/build.ps1` 会自动读取该 DLL 并内嵌进 Windows 单文件 exe。

主机端冒烟测试（不依赖 Android）：

```powershell
cargo run --release --locked --example smoke -- <trunk.gguf> <film.gguf> <yomi.gguf> "测试文本" out.wav
```

## 已知限制

- 首次使用某个音色时会解压并校验全部模型（约 8.5 MB），之后走 `filesDir/mili_tts/v0.3.1/.ready` 标记直接使用。
- 每次合成需重新加载模型并在调用结束后释放；PC 上单句（约 11–15 秒音频）耗时约 2.5–3.8 秒，手机端速度与内存占用尚待真机验证。
- JNI 调用失败（缺少 ABI 库、解压校验失败、内存不足等）会抛 `IllegalStateException`，Kotlin 侧捕获后自动回退系统 TTS。
