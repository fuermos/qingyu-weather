//! Windows 桌面端 C ABI：供 C# / P/Invoke 调用，与 Android JNI 共用 `synth::synthesize_to_wav`。

use std::ffi::{CStr, CString, c_char};
use std::panic::{AssertUnwindSafe, catch_unwind};
use std::path::Path;
use std::ptr;

use crate::synth::synthesize_to_wav;

fn read_required(ptr: *const c_char, name: &str) -> Result<String, String> {
    if ptr.is_null() {
        return Err(format!("{name} 不能为空"));
    }
    unsafe { CStr::from_ptr(ptr) }
        .to_str()
        .map(|s| s.to_owned())
        .map_err(|_| format!("{name} 不是有效的 UTF-8 字符串"))
}

fn sanitize_cstring(msg: &str) -> CString {
    let clean = msg.replace('\0', " ");
    CString::new(clean).unwrap_or_else(|_| CString::new("mili-tts 错误").unwrap())
}

fn record_error(msg: &str, err_out: *mut *mut c_char) {
    let cstr = sanitize_cstring(msg);
    if !err_out.is_null() {
        unsafe {
            *err_out = cstr.into_raw();
        }
    }
}

/// 合成 UTF-8 文本为 44 字节头的 RIFF PCM_16 单声道 WAV。
///
/// 返回 0 表示成功；成功时调用方拥有 `*out_buf`（`*out_len` 字节），需用 `mili_tts_free_buffer` 释放。
/// 失败时返回非 0，若 `err_out` 非空则写入需用 `mili_tts_free_string` 释放的错误信息。
#[unsafe(no_mangle)]
pub unsafe extern "C" fn mili_tts_synthesize_wav(
    trunk_path: *const c_char,
    film_path: *const c_char,
    yomi_path: *const c_char,
    text_utf8: *const c_char,
    out_buf: *mut *mut u8,
    out_len: *mut usize,
    err_out: *mut *mut c_char,
) -> i32 {
    if !out_buf.is_null() {
        unsafe { *out_buf = ptr::null_mut() };
    }
    if !out_len.is_null() {
        unsafe { *out_len = 0 };
    }
    if !err_out.is_null() {
        unsafe { *err_out = ptr::null_mut() };
    }

    let result = catch_unwind(AssertUnwindSafe(|| -> Result<Vec<u8>, String> {
        if out_buf.is_null() || out_len.is_null() {
            return Err("输出缓冲区参数不能为空".to_string());
        }
        let trunk = read_required(trunk_path, "trunk_path")?;
        let film = read_required(film_path, "film_path")?;
        let yomi = read_required(yomi_path, "yomi_path")?;
        let text = read_required(text_utf8, "text_utf8")?;
        synthesize_to_wav(Path::new(&trunk), Path::new(&film), Path::new(&yomi), &text)
    }));

    match result {
        Ok(Ok(wav)) => {
            let mut boxed = wav.into_boxed_slice();
            let len = boxed.len();
            let ptr = boxed.as_mut_ptr();
            std::mem::forget(boxed);
            unsafe {
                *out_buf = ptr;
                *out_len = len;
            }
            0
        }
        Ok(Err(message)) => {
            record_error(&message, err_out);
            1
        }
        Err(_) => {
            record_error("mili-tts 离线语音合成发生内部异常", err_out);
            1
        }
    }
}

#[unsafe(no_mangle)]
pub unsafe extern "C" fn mili_tts_free_buffer(buf: *mut u8, len: usize) {
    let _ = catch_unwind(AssertUnwindSafe(|| {
        if !buf.is_null() && len > 0 {
            unsafe {
                drop(Box::from_raw(ptr::slice_from_raw_parts_mut(buf, len)));
            }
        }
    }));
}

#[unsafe(no_mangle)]
pub unsafe extern "C" fn mili_tts_free_string(ptr_c: *mut c_char) {
    let _ = catch_unwind(AssertUnwindSafe(|| {
        if !ptr_c.is_null() {
            unsafe {
                drop(CString::from_raw(ptr_c));
            }
        }
    }));
}
