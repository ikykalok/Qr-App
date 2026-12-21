mod renderer;

use jni::objects::{JByteBuffer, JClass, JFloatArray, JIntArray, JString};
use jni::sys::{jboolean, jfloat, jint, jstring};
use jni::JNIEnv;
use renderer::{
    create_qr_matrix, export_qr_png_to_path, render_qr_into_rgba, validate_qr_readability,
    SourceImage, StudioParams,
};
use std::panic::{catch_unwind, AssertUnwindSafe};
use std::slice;
use std::sync::Mutex;

static SOURCE_IMAGE: Mutex<Option<SourceImage>> = Mutex::new(None);

fn to_jstring(env: &mut JNIEnv, s: &str) -> jstring {
    env.new_string(s)
        .map(|js| js.into_raw())
        .unwrap_or(std::ptr::null_mut())
}

fn read_studio_params(
    env: &JNIEnv,
    float_arr: &JFloatArray,
    int_arr: &JIntArray,
) -> StudioParams {
    let f_len = env.get_array_length(float_arr).unwrap_or(0).max(0) as usize;
    let mut floats = vec![0.0f32; f_len];
    if f_len > 0 {
        let _ = env.get_float_array_region(float_arr, 0, &mut floats);
    }
    let i_len = env.get_array_length(int_arr).unwrap_or(0).max(0) as usize;
    let mut ints = vec![0i32; i_len];
    if i_len > 0 {
        let _ = env.get_int_array_region(int_arr, 0, &mut ints);
    }
    StudioParams::from_arrays(&floats, &ints)
}

#[no_mangle]
pub extern "system" fn Java_com_ikylalok_qr_nativeengine_QrNativeEngine_nativeGetQrMatrixInfo<
    'local,
>(
    mut env: JNIEnv<'local>,
    _class: JClass<'local>,
    payload: JString<'local>,
) -> jstring {
    let res = catch_unwind(AssertUnwindSafe(|| {
        let raw: String = env
            .get_string(&payload)
            .map(|s| s.into())
            .unwrap_or_default();
        match create_qr_matrix(&raw) {
            Ok(info) => format!("OK\n{}\n{}", info.size, info.normalized_payload),
            Err(err) => format!("ERR\n{}", err),
        }
    }));

    match res {
        Ok(msg) => to_jstring(&mut env, &msg),
        Err(_) => to_jstring(&mut env, "ERR\nNative QR matrix error"),
    }
}

#[no_mangle]
pub extern "system" fn Java_com_ikylalok_qr_nativeengine_QrNativeEngine_nativeSetSourceImage<
    'local,
>(
    mut env: JNIEnv<'local>,
    _class: JClass<'local>,
    rgba_buffer: JByteBuffer<'local>,
    width: jint,
    height: jint,
) -> jboolean {
    let res = catch_unwind(AssertUnwindSafe(|| {
        if width <= 0 || height <= 0 {
            return false;
        }
        let w = width as u32;
        let h = height as u32;
        let expected = (w as usize).saturating_mul(h as usize).saturating_mul(4);
        let ptr = match env.get_direct_buffer_address(&rgba_buffer) {
            Ok(p) => p,
            Err(_) => return false,
        };
        let cap = match env.get_direct_buffer_capacity(&rgba_buffer) {
            Ok(c) => c as usize,
            Err(_) => return false,
        };
        if cap < expected || ptr.is_null() {
            return false;
        }
        let slice = unsafe { slice::from_raw_parts(ptr, expected) };
        let rgba = slice.to_vec();
        if let Ok(mut guard) = SOURCE_IMAGE.lock() {
            *guard = Some(SourceImage {
                width: w,
                height: h,
                rgba,
            });
            return true;
        }
        false
    }));

    if matches!(res, Ok(true)) {
        1
    } else {
        0
    }
}

#[no_mangle]
pub extern "system" fn Java_com_ikylalok_qr_nativeengine_QrNativeEngine_nativeClearSourceImage<
    'local,
>(
    _env: JNIEnv<'local>,
    _class: JClass<'local>,
) {
    let _ = catch_unwind(AssertUnwindSafe(|| {
        if let Ok(mut guard) = SOURCE_IMAGE.lock() {
            *guard = None;
        }
    }));
}

#[no_mangle]
pub extern "system" fn Java_com_ikylalok_qr_nativeengine_QrNativeEngine_nativeRenderQrPreview<
    'local,
>(
    mut env: JNIEnv<'local>,
    _class: JClass<'local>,
    payload: JString<'local>,
    out_buffer: JByteBuffer<'local>,
    out_size: jint,
    float_params: JFloatArray<'local>,
    int_params: JIntArray<'local>,
    has_image: jboolean,
    draw_outline: jboolean,
    intro_time: jfloat,
) -> jfloat {
    let res = catch_unwind(AssertUnwindSafe(|| {
        if out_size <= 0 {
            return -1.0f32;
        }
        let sz = out_size as usize;
        let expected = sz.saturating_mul(sz).saturating_mul(4);
        let ptr = match env.get_direct_buffer_address(&out_buffer) {
            Ok(p) => p,
            Err(_) => return -1.0f32,
        };
        let cap = match env.get_direct_buffer_capacity(&out_buffer) {
            Ok(c) => c as usize,
            Err(_) => return -1.0f32,
        };
        if cap < expected || ptr.is_null() {
            return -1.0f32;
        }

        let raw: String = env
            .get_string(&payload)
            .map(|s| s.into())
            .unwrap_or_default();
        let matrix = match create_qr_matrix(&raw) {
            Ok(m) => m,
            Err(_) => return -1.0f32,
        };

        let params = read_studio_params(&env, &float_params, &int_params);
        let intro = if intro_time >= 0.0 {
            Some(intro_time)
        } else {
            None
        };
        let out_slice = unsafe { slice::from_raw_parts_mut(ptr, expected) };

        let use_img = has_image != 0;
        let guard = SOURCE_IMAGE.lock().ok();
        let src_ref = if use_img {
            guard.as_ref().and_then(|g| g.as_ref())
        } else {
            None
        };

        render_qr_into_rgba(
            out_slice,
            sz,
            &matrix,
            &params,
            src_ref,
            draw_outline != 0,
            intro,
        )
    }));

    res.unwrap_or(-1.0f32)
}

#[no_mangle]
pub extern "system" fn Java_com_ikylalok_qr_nativeengine_QrNativeEngine_nativeExportQrPng<'local>(
    mut env: JNIEnv<'local>,
    _class: JClass<'local>,
    payload: JString<'local>,
    out_path: JString<'local>,
    target_size: jint,
    float_params: JFloatArray<'local>,
    int_params: JIntArray<'local>,
    has_image: jboolean,
) -> jstring {
    let res = catch_unwind(AssertUnwindSafe(|| {
        if target_size <= 0 {
            return "ERR\nInvalid export size".to_string();
        }
        let raw: String = env
            .get_string(&payload)
            .map(|s| s.into())
            .unwrap_or_default();
        let path: String = env
            .get_string(&out_path)
            .map(|s| s.into())
            .unwrap_or_default();
        let matrix = match create_qr_matrix(&raw) {
            Ok(m) => m,
            Err(e) => return format!("ERR\n{}", e),
        };
        let params = read_studio_params(&env, &float_params, &int_params);
        let use_img = has_image != 0;
        let guard = SOURCE_IMAGE.lock().ok();
        let src_ref = if use_img {
            guard.as_ref().and_then(|g| g.as_ref())
        } else {
            None
        };
        match export_qr_png_to_path(&path, target_size as usize, &matrix, &params, src_ref) {
            Ok(()) => "OK".to_string(),
            Err(e) => format!("ERR\n{}", e),
        }
    }));

    match res {
        Ok(msg) => to_jstring(&mut env, &msg),
        Err(_) => to_jstring(&mut env, "ERR\nNative export error"),
    }
}

#[no_mangle]
pub extern "system" fn Java_com_ikylalok_qr_nativeengine_QrNativeEngine_nativeValidateQrReadability<
    'local,
>(
    mut env: JNIEnv<'local>,
    _class: JClass<'local>,
    payload: JString<'local>,
    float_params: JFloatArray<'local>,
    int_params: JIntArray<'local>,
    has_image: jboolean,
    risk: jfloat,
) -> jstring {
    let res = catch_unwind(AssertUnwindSafe(|| {
        let raw: String = env
            .get_string(&payload)
            .map(|s| s.into())
            .unwrap_or_default();
        let matrix = match create_qr_matrix(&raw) {
            Ok(m) => m,
            Err(_) => return "good\n\n".to_string(),
        };
        let params = read_studio_params(&env, &float_params, &int_params);
        let use_img = has_image != 0;
        let guard = SOURCE_IMAGE.lock().ok();
        let src_ref = if use_img {
            guard.as_ref().and_then(|g| g.as_ref())
        } else {
            None
        };
        let (status, label, detail) =
            validate_qr_readability(&matrix, &params, src_ref, risk);
        format!("{}\n{}\n{}", status, label, detail)
    }));

    match res {
        Ok(msg) => to_jstring(&mut env, &msg),
        Err(_) => to_jstring(&mut env, "good\n\n"),
    }
}
