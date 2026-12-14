//! JNI boundary: versioned catalogue snapshots and a separate explicit local playlist import.
#[cfg(any(test, target_os = "android"))]
use crate::{catalog_wire::response, provider::Unconfigured};
#[cfg(target_os = "android")]
use jni::{JNIEnv, objects::{JClass,JString}, sys::{jint,jstring}};
#[cfg(target_os = "android")]
use std::ptr;

#[cfg(target_os = "android")]
#[no_mangle]
pub extern "system" fn Java_org_kinolite_probe_NativeCore_abiVersion(
    _env: JNIEnv, _class: JClass,
) -> jint { 4 }

#[cfg(target_os = "android")]
#[no_mangle]
pub extern "system" fn Java_org_kinolite_probe_NativeCore_catalogJson(
    mut env: JNIEnv, _class: JClass, kind: jint, arg: JString, cursor: JString,
) -> jstring {
    let result = std::panic::catch_unwind(std::panic::AssertUnwindSafe(|| {
        let arg: String = env.get_string(&arg).ok()?.into();
        let cursor: String = env.get_string(&cursor).ok()?.into();
        let data = response(&Unconfigured,kind,&arg,&cursor).to_string();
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
pub extern "system" fn Java_org_kinolite_probe_NativeCore_parsePlaylistJson(
    mut env: JNIEnv, _class: JClass, raw: JString,
) -> jstring {
    let result=std::panic::catch_unwind(std::panic::AssertUnwindSafe(|| {
        let input:String=env.get_string(&raw).ok()?.into();
        let data=crate::playlist::parse(&input).to_string();
        env.new_string(data).ok().map(|s|s.into_raw())
    }));
    match result {Ok(Some(value))=>value,_=>ptr::null_mut()}
}
