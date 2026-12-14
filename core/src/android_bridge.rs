//! Small, stateless JNI boundary. No credentials or playback permissions cross it.
use crate::provider::{Provider, ProviderError, Unconfigured};
use std::ffi::c_void;

const ABI_VERSION: i32 = 1;
const NOT_CONFIGURED: i32 = 1;
const UNAVAILABLE: i32 = 2;
const INVALID_SECTION: i32 = 3;

fn section_status(section: i32) -> i32 {
    // Do not create mock catalogue items or treat login as provider entitlement.
    let provider = Unconfigured;
    let result = match section {
        0 => provider.channels().map(|_| ()),
        1 => provider.series_page("", None).map(|_| ()),
        _ => return INVALID_SECTION,
    };
    match result {
        Err(ProviderError::NotConfigured) => NOT_CONFIGURED,
        _ => UNAVAILABLE,
    }
}

// JNI uses an environment pointer and a class pointer for static native methods.
// They are opaque here and never dereferenced; only primitive jint values are exchanged.
#[no_mangle]
pub extern "system" fn Java_org_kinolite_probe_NativeCore_abiVersion(
    _env: *mut c_void, _class: *mut c_void,
) -> i32 { ABI_VERSION }

#[no_mangle]
pub extern "system" fn Java_org_kinolite_probe_NativeCore_sectionStatus(
    _env: *mut c_void, _class: *mut c_void, section: i32,
) -> i32 { section_status(section) }

#[cfg(test)]
mod tests {
    use super::*;
    #[test]
    fn both_sections_report_missing_provider() {
        assert_eq!(section_status(0), NOT_CONFIGURED);
        assert_eq!(section_status(1), NOT_CONFIGURED);
    }
    #[test]
    fn invalid_section_is_rejected() {
        assert_eq!(section_status(-1), INVALID_SECTION);
        assert_eq!(section_status(2), INVALID_SECTION);
    }
}
