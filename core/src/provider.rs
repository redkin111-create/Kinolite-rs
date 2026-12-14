//! Boundary for an authorized content provider. No private API or credentials.
use crate::{Access,PlaybackGate,playback_gate};
use crate::catalog::{Channel,Series,Episode,Selection};
use crate::epg::Programme;

#[derive(Debug,Clone,Copy,PartialEq,Eq)]
pub enum ProviderError { NotConfigured, SignInRequired, AccessDenied, Network, Unsupported, InvalidResponse }

/// The adapter must independently verify access for the current account and item.
/// A DRM device test is not a subscription check.
pub trait Provider {
    fn channels(&self) -> Result<Vec<Channel>,ProviderError>;
    fn channel_group(&self,_id:&str)->Option<&str>{None}
    fn series_page(&self, query: &str, cursor: Option<&str>) -> Result<SeriesPage,ProviderError>;
    fn episodes(&self, series_id:&str) -> Result<Vec<Episode>,ProviderError>;
    /// Optional, bounded guide for one channel at a time.
    fn programmes(&self, _channel_id:&str, _now:i64) -> Result<Vec<Programme>,ProviderError> { Err(ProviderError::Unsupported) }
    fn entitlement(&self, item:&Selection) -> Result<Access,ProviderError>;
}

#[derive(Debug)]
pub struct SeriesPage { pub items:Vec<Series>, pub next_cursor:Option<String> }

/// Deliberately unavailable until a permitted provider adapter exists.
pub struct Unconfigured;
impl Provider for Unconfigured {
    fn channels(&self)->Result<Vec<Channel>,ProviderError>{Err(ProviderError::NotConfigured)}
    fn series_page(&self,_:&str,_:Option<&str>)->Result<SeriesPage,ProviderError>{Err(ProviderError::NotConfigured)}
    fn episodes(&self,_:&str)->Result<Vec<Episode>,ProviderError>{Err(ProviderError::NotConfigured)}
    fn programmes(&self,_:&str,_:i64)->Result<Vec<Programme>,ProviderError>{Err(ProviderError::NotConfigured)}
    fn entitlement(&self,_:&Selection)->Result<Access,ProviderError>{Err(ProviderError::NotConfigured)}
}

/// No playback permission is inferred from a failed lookup.
pub fn authorize(p:&dyn Provider,device:Access,item:&Selection)->Result<PlaybackGate,ProviderError>{
    if device!=Access::Granted { return Ok(playback_gate(device,Access::Unknown)); }
    Ok(playback_gate(device,p.entitlement(item)?))
}

#[cfg(test)]
mod tests {
    use super::*;
    #[test] fn missing_provider_never_grants_access() {
        let item=Selection::Channel{id:"test".into()};
        assert_eq!(authorize(&Unconfigured,Access::Granted,&item),Err(ProviderError::NotConfigured));
        assert_eq!(authorize(&Unconfigured,Access::Unknown,&item),Ok(PlaybackGate::AwaitDeviceTest));
    }
    #[test] fn unconfigured_catalog_is_explicit_error() {
        assert_eq!(Unconfigured.channels(),Err(ProviderError::NotConfigured));
        assert!(matches!(Unconfigured.series_page("",None),Err(ProviderError::NotConfigured)));
    }
}
