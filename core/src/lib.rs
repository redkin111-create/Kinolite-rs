//! TV domain core and minimal JNI status bridge.
pub mod catalog;
pub mod provider;
pub mod epg;
pub mod iptv;
pub mod vod;
mod android_bridge;
#[cfg(any(target_os = "android", feature = "torrent-host-test"))]
pub mod torrent_android;
#[cfg(any(test,target_os = "android",feature = "torrent-host-test"))]
mod torrent_storage;
mod catalog_wire;
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum Access { Unknown, Denied, Granted }
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum PlaybackGate { AwaitDeviceTest, DeviceUnsupported, AwaitProvider, ProviderDenied, Ready }
/// A DRM test is not a provider entitlement. No fallback from denial to playback.
pub fn playback_gate(device: Access, provider: Access) -> PlaybackGate {
    match (device, provider) {
        (Access::Unknown, _) => PlaybackGate::AwaitDeviceTest,
        (Access::Denied, _) => PlaybackGate::DeviceUnsupported,
        (Access::Granted, Access::Unknown) => PlaybackGate::AwaitProvider,
        (Access::Granted, Access::Denied) => PlaybackGate::ProviderDenied,
        (Access::Granted, Access::Granted) => PlaybackGate::Ready,
    }
}
#[cfg(test)]
mod tests {
    use super::*;
    #[test] fn only_two_positive_checks_allow_playback() {
        for d in [Access::Unknown, Access::Denied, Access::Granted] {
            for p in [Access::Unknown, Access::Denied, Access::Granted] {
                assert_eq!(playback_gate(d,p)==PlaybackGate::Ready, d==Access::Granted && p==Access::Granted);
            }
        }
    }
    #[test] fn successful_demo_is_not_service_access() {
        assert_eq!(playback_gate(Access::Granted,Access::Unknown),PlaybackGate::AwaitProvider);
    }
}
