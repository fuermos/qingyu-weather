//! JNI bridge for 晴屿天气.
//!
//! Kotlin 侧每次播报调用一次 `nativeSynthesize`：在本次调用内加载共享双语 trunk、
//! 预加载音色 FiLM 适配器与 `mili-yomi-zh`，合成完即释放。这样无需维护跨调用句柄，
//! 也不会让常驻内存多出几十 MiB。中文与英文都由同一颗 v0.3.1 双语 trunk 合成。

use std::panic::{catch_unwind, AssertUnwindSafe};
use std::path::Path;

use jni::JNIEnv;
use jni::objects::{JClass, JString};
use jni::sys::jbyteArray;

use crate::synth::synthesize_to_wav;

fn jstring_to_string(env: &mut JNIEnv, value: &JString) -> Result<String, String> {
    env.get_string(value)
        .map(|s| s.into())
        .map_err(|e| format!("读取字符串参数失败：{e}"))
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_qingyu_weather_tts_MiliTtsNative_nativeSynthesize(
    mut env: JNIEnv,
    _class: JClass,
    trunk_path: JString,
    film_path: JString,
    yomi_path: JString,
    text: JString,
) -> jbyteArray {
    let result = catch_unwind(AssertUnwindSafe(|| -> Result<Vec<u8>, String> {
        let trunk = jstring_to_string(&mut env, &trunk_path)?;
        let film = jstring_to_string(&mut env, &film_path)?;
        let yomi = jstring_to_string(&mut env, &yomi_path)?;
        let text = jstring_to_string(&mut env, &text)?;
        synthesize_to_wav(Path::new(&trunk), Path::new(&film), Path::new(&yomi), &text)
    }));

    match result {
        Ok(Ok(wav)) => match env.byte_array_from_slice(&wav) {
            Ok(array) => array.into_raw(),
            Err(e) => {
                let _ = env.throw_new(
                    "java/lang/IllegalStateException",
                    format!("mili-tts 返回音频失败：{e}"),
                );
                std::ptr::null_mut()
            }
        },
        Ok(Err(message)) => {
            let _ = env.throw_new("java/lang/IllegalStateException", message);
            std::ptr::null_mut()
        }
        Err(_) => {
            let _ = env.throw_new(
                "java/lang/IllegalStateException",
                "mili-tts 离线语音合成发生内部异常",
            );
            std::ptr::null_mut()
        }
    }
}
