//! JNI boundary: versioned JSON catalogue snapshots, catalogues omit stream URLs; only explicit selection resolves a user-provided IPTV URL.
#[cfg(any(test, target_os = "android"))]
use crate::{catalog_wire::response, provider::Unconfigured};
#[cfg(target_os = "android")]
use jni::{JNIEnv, objects::{JClass,JString}, sys::{jint,jstring}, objects::JByteArray};
#[cfg(target_os = "android")]
use std::{ptr, sync::{Mutex, atomic::{AtomicU64, Ordering}}};
#[cfg(target_os = "android")]
static IPTV: Mutex<Option<crate::iptv::IptvPlaylist>> = Mutex::new(None);
#[cfg(target_os = "android")]
static REVISION: AtomicU64 = AtomicU64::new(1);

#[cfg(target_os = "android")]
#[no_mangle]
pub extern "system" fn Java_org_kinolite_probe_NativeCore_abiVersion(
    _env: JNIEnv, _class: JClass,
) -> jint { 8 }

#[cfg(target_os = "android")]
#[no_mangle]
pub extern "system" fn Java_org_kinolite_probe_NativeCore_catalogJson(
    mut env: JNIEnv, _class: JClass, kind: jint, arg: JString, cursor: JString,
) -> jstring {
    let result = std::panic::catch_unwind(std::panic::AssertUnwindSafe(|| {
        let arg: String = env.get_string(&arg).ok()?.into();
        let cursor: String = env.get_string(&cursor).ok()?.into();
        let state = IPTV.lock().ok()?;
        let data = if kind == 0 || kind == 3 {
            match state.as_ref() {
                Some(playlist) => response(playlist,kind,&arg,&cursor),
                None => response(&Unconfigured,kind,&arg,&cursor),
            }
        } else { response(&Unconfigured,kind,&arg,&cursor) }.to_string();
        env.new_string(data).ok().map(|s| s.into_raw())
    }));
    match result { Ok(Some(value)) => value, _ => ptr::null_mut() }
}

#[cfg(test)]
mod tests {
    use super::*;
    #[test] fn both_sections_report_missing_provider() {
        assert_eq!(response(&Unconfigured,0,"","")["status"], "not_configured");
        assert_eq!(response(&Unconfigured,1,"","")["status"], "not_configured");
    }
    #[test] fn invalid_section_is_rejected() {
        assert_eq!(response(&Unconfigured,-1,"","")["status"],"invalid_request");
        assert_eq!(response(&Unconfigured,4,"","")["status"],"invalid_request");
    }
}

#[cfg(target_os = "android")]
#[no_mangle]
pub extern "system" fn Java_org_kinolite_probe_NativeCore_importM3u(
    env: JNIEnv, _class: JClass, bytes: JByteArray,
) -> jstring {
    let result=std::panic::catch_unwind(std::panic::AssertUnwindSafe(|| {
        let status=if env.get_array_length(&bytes).ok()? as usize > crate::iptv::MAX_PLAYLIST_BYTES { "too_large" } else {
            let bytes=env.convert_byte_array(&bytes).ok()?;
            let revision=REVISION.fetch_add(1,Ordering::Relaxed);
            match crate::iptv::IptvPlaylist::parse(&bytes,revision) {
                Ok(playlist)=>{ *IPTV.lock().ok()?=Some(playlist); "ok" },
                Err(error)=>error.code(),
            }
        };
        env.new_string(status).ok().map(|s|s.into_raw())
    }));
    match result { Ok(Some(v))=>v, _=>ptr::null_mut() }
}

#[cfg(target_os = "android")]
#[no_mangle]
pub extern "system" fn Java_org_kinolite_probe_NativeCore_resolveIptv(
    mut env: JNIEnv, _class: JClass, id: JString,
) -> jstring {
    let result=std::panic::catch_unwind(std::panic::AssertUnwindSafe(|| {
        let id:String=env.get_string(&id).ok()?.into();
        if id.len()>256 { return None; }
        let state=IPTV.lock().ok()?;
        let url=state.as_ref()?.stream(&id)?;
        env.new_string(url).ok().map(|s|s.into_raw())
    }));
    match result { Ok(Some(v))=>v, _=>ptr::null_mut() }
}

#[cfg(target_os = "android")]
#[no_mangle]
pub extern "system" fn Java_org_kinolite_probe_NativeCore_validateM3u(
    env: JNIEnv, _class: JClass, bytes: JByteArray,
) -> jstring {
    let result=std::panic::catch_unwind(std::panic::AssertUnwindSafe(|| {
        let status=if env.get_array_length(&bytes).ok()? as usize > crate::iptv::MAX_PLAYLIST_BYTES { "too_large" } else {
            let bytes=env.convert_byte_array(&bytes).ok()?;
            match crate::iptv::IptvPlaylist::parse(&bytes,0) {
                Ok(_)=>"ok", Err(error)=>error.code(),
            }
        };
        env.new_string(status).ok().map(|s|s.into_raw())
    }));
    match result { Ok(Some(v))=>v, _=>ptr::null_mut() }
}

#[cfg(target_os = "android")]
#[no_mangle]
pub extern "system" fn Java_org_kinolite_probe_NativeCore_clearM3u(
    _env: JNIEnv, _class: JClass,
) -> jint {
    match IPTV.lock() { Ok(mut state)=>{ *state=None; 1 }, Err(_)=>0 }
}

#[cfg(target_os = "android")]
#[no_mangle]
pub extern "system" fn Java_org_kinolite_probe_NativeCore_adjacentIptv(
    mut env: JNIEnv, _class: JClass, id: JString, forward: jint,
) -> jstring {
    let result=std::panic::catch_unwind(std::panic::AssertUnwindSafe(|| {
        let id:String=env.get_string(&id).ok()?.into();
        if id.len()>256 { return None; }
        let state=IPTV.lock().ok()?;
        let next=state.as_ref()?.adjacent(&id,forward!=0)?;
        env.new_string(next).ok().map(|s|s.into_raw())
    }));
    match result { Ok(Some(v))=>v, _=>ptr::null_mut() }
}

#[cfg(target_os = "android")]
#[no_mangle]
pub extern "system" fn Java_org_kinolite_probe_NativeCore_tvgId(
    mut env: JNIEnv, _class: JClass, id: JString,
) -> jstring {
    let result=std::panic::catch_unwind(std::panic::AssertUnwindSafe(|| {
        let id:String=env.get_string(&id).ok()?.into();
        if id.len()>256 { return None; }
        let state=IPTV.lock().ok()?;
        let key=state.as_ref()?.tvg_id(&id)?;
        env.new_string(key).ok().map(|s|s.into_raw())
    }));
    match result { Ok(Some(v))=>v, _=>ptr::null_mut() }
}
