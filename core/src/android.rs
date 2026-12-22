//! Jembatan JNI untuk kelas Java `id.ringantv.app.Core`.
use crate::App;
use jni::objects::{JClass, JObject, JString};
use jni::sys::{jboolean, jint, jobjectArray};
use jni::JNIEnv;
use std::path::Path;
use std::sync::{Mutex, MutexGuard, OnceLock};

fn app() -> MutexGuard<'static, App> {
    static APP: OnceLock<Mutex<App>> = OnceLock::new();
    APP.get_or_init(Default::default).lock().unwrap_or_else(|e| e.into_inner())
}

/// Teks Java ke Rust; `null` menjadi None.
fn text(env: &mut JNIEnv, s: &JString) -> Option<String> {
    if s.is_null() {
        return None;
    }
    env.get_string(s).ok().map(Into::into)
}

fn array(env: &mut JNIEnv, items: &[&str]) -> jobjectArray {
    let build = |env: &mut JNIEnv| -> jni::errors::Result<jobjectArray> {
        let out = env.new_object_array(items.len() as jint, "java/lang/String", JObject::null())?;
        for (i, s) in items.iter().enumerate() {
            let s = env.new_string(s)?;
            env.set_object_array_element(&out, i as jint, &s)?;
            env.delete_local_ref(s)?;
        }
        Ok(out.into_raw())
    };
    build(env).unwrap_or(std::ptr::null_mut())
}

#[no_mangle]
pub extern "system" fn Java_id_ringantv_app_Core_load(
    mut env: JNIEnv, _: JClass, playlist: JString, favorites: JString,
) -> jint {
    let (Some(p), Some(f)) = (text(&mut env, &playlist), text(&mut env, &favorites)) else { return -1 };
    match crate::read(Path::new(&p), Path::new(&f)) {
        Ok(data) => app().install(data, Path::new(&f)) as jint,
        Err(e) => {
            let _ = env.throw_new("java/io/IOException", e.to_string());
            -1
        }
    }
}

#[no_mangle]
pub extern "system" fn Java_id_ringantv_app_Core_count(_: JNIEnv, _: JClass) -> jint {
    app().count() as jint
}

#[no_mangle]
pub extern "system" fn Java_id_ringantv_app_Core_groups(mut env: JNIEnv, _: JClass) -> jobjectArray {
    let app = app();
    let groups: Vec<&str> = app.groups().iter().map(String::as_str).collect();
    array(&mut env, &groups)
}

#[no_mangle]
pub extern "system" fn Java_id_ringantv_app_Core_query(
    mut env: JNIEnv, _: JClass, group: JString, query: JString, only_favorites: jboolean,
) -> jint {
    let group = text(&mut env, &group);
    let query = text(&mut env, &query).unwrap_or_default();
    app().query(group.as_deref(), &query, only_favorites != 0) as jint
}

/// Isi: nama, grup, url, user-agent, referer, "1" bila favorit. Null bila di luar daftar.
#[no_mangle]
pub extern "system" fn Java_id_ringantv_app_Core_item(mut env: JNIEnv, _: JClass, position: jint) -> jobjectArray {
    let app = app();
    match usize::try_from(position).ok().and_then(|p| app.item(p)) {
        Some((i, favorite)) => {
            let star = if favorite { "1" } else { "" };
            array(&mut env, &[i.name, i.group, i.url, i.user_agent, i.referer, star])
        }
        None => std::ptr::null_mut(),
    }
}

#[no_mangle]
pub extern "system" fn Java_id_ringantv_app_Core_toggleFavorite(mut env: JNIEnv, _: JClass, position: jint) -> jboolean {
    let result = app().toggle_favorite(usize::try_from(position).unwrap_or(usize::MAX));
    match result {
        Ok(on) => on as jboolean,
        Err(e) => {
            let _ = env.throw_new("java/io/IOException", e.to_string());
            0
        }
    }
}
