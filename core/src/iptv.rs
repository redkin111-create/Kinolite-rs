//! Bounded, user-supplied Extended M3U channel catalogue. No network or bundled sources.
use crate::{Access, catalog::{Channel, Episode, Selection, MAX_CHANNELS},
    provider::{Provider, ProviderError, SeriesPage}};
use url::Url;

pub const MAX_PLAYLIST_BYTES: usize = 1024 * 1024;
const MAX_LINE: usize = 8192;
const MAX_URL: usize = 4096;

#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum PlaylistError { TooLarge, Invalid, Unsupported, TooManyChannels, Empty }
impl PlaylistError {
    pub fn code(self) -> &'static str { match self {
        Self::TooLarge => "too_large", Self::Invalid => "invalid_playlist",
        Self::Unsupported => "unsupported_playlist", Self::TooManyChannels => "too_many_channels",
        Self::Empty => "empty_playlist",
    }}
}
struct Entry { channel: Channel, url: String, tvg_id: Option<String>, group: Option<String> }
pub struct IptvPlaylist { entries: Vec<Entry> }

fn split_info(info: &str) -> Option<(&str, &str)> {
    let mut quoted = false;
    for (i,c) in info.char_indices() {
        if c == '"' { quoted = !quoted; }
        if c == ',' && !quoted { return Some((&info[..i], info[i+1..].trim())); }
    }
    None
}
fn attribute(info: &str, name: &str) -> Option<String> {
    // Whitespace-separated attributes with quoted values; never interpret commands.
    let mut rest = info.trim();
    while !rest.is_empty() {
        let end = rest.find(|c: char| c.is_whitespace() || c == '=').unwrap_or(rest.len());
        let key = &rest[..end];
        rest = rest[end..].trim_start();
        if let Some(after) = rest.strip_prefix('=') {
            rest = after.trim_start();
            let (value, next) = if let Some(quoted) = rest.strip_prefix('"') {
                let end = quoted.find('"')?;
                (&quoted[..end], &quoted[end+1..])
            } else {
                let end = rest.find(char::is_whitespace).unwrap_or(rest.len());
                (&rest[..end], &rest[end..])
            };
            if key == name && !value.is_empty() && value.len() <= 256 && !value.chars().any(char::is_control) {
                return Some(value.to_owned());
            }
            rest = next.trim_start();
        } else if key.is_empty() {
            return None;
        }
    }
    None
}
fn validate_url(raw: &str) -> Result<String,PlaylistError> {
    if raw.len() > MAX_URL || raw.chars().any(|c| c.is_control() || c.is_whitespace()) || raw.contains('|') {
        return Err(PlaylistError::Invalid);
    }
    let parsed = Url::parse(raw).map_err(|_| PlaylistError::Invalid)?;
    if parsed.scheme() != "https" { return Err(PlaylistError::Unsupported); }
    if parsed.host_str().is_none() || !parsed.username().is_empty() || parsed.password().is_some() || parsed.fragment().is_some() {
        return Err(PlaylistError::Invalid);
    }
    // Preserve signed query strings exactly; parser is validation only.
    if !raw.starts_with("https://") || raw.contains('\\') { return Err(PlaylistError::Invalid); }
    Ok(raw.to_owned())
}
impl IptvPlaylist {
    pub fn parse(bytes: &[u8], revision: u64) -> Result<Self,PlaylistError> {
        if bytes.len() > MAX_PLAYLIST_BYTES { return Err(PlaylistError::TooLarge); }
        let text = std::str::from_utf8(bytes).map_err(|_| PlaylistError::Invalid)?;
        let mut lines = text.trim_start_matches('\u{feff}').lines().map(str::trim).filter(|l| !l.is_empty());
        let header = lines.next().ok_or(PlaylistError::Empty)?;
        if header.len() > MAX_LINE { return Err(PlaylistError::TooLarge); }
        if header.split_whitespace().next() != Some("#EXTM3U") { return Err(PlaylistError::Invalid); }
        let mut entries = Vec::new();
        let mut pending: Option<(String,Option<String>,Option<String>)> = None;
        for line in lines {
            if line.len() > MAX_LINE { return Err(PlaylistError::TooLarge); }
            if line.starts_with("#EXT-X-") || line.starts_with("#EXTVLCOPT") || line.starts_with("#KODIPROP") {
                return Err(PlaylistError::Unsupported);
            }
            if let Some(info) = line.strip_prefix("#EXTINF:") {
                if pending.is_some() { return Err(PlaylistError::Invalid); }
                let (meta,title) = split_info(info).ok_or(PlaylistError::Invalid)?;
                if title.is_empty() || title.len()>1024 || title.chars().any(char::is_control) {
                    return Err(PlaylistError::Invalid);
                }
                pending = Some((title.to_owned(), attribute(meta,"tvg-id"),attribute(meta,"group-title")));
            } else if !line.starts_with('#') {
                let (title,tvg_id,group) = pending.take().ok_or(PlaylistError::Invalid)?;
                if entries.len() >= MAX_CHANNELS { return Err(PlaylistError::TooManyChannels); }
                let url = validate_url(line)?;
                let id = format!("iptv:{revision}:{}", entries.len());
                entries.push(Entry { channel:Channel { id,title }, url, tvg_id, group });
            }
        }
        if pending.is_some() { return Err(PlaylistError::Invalid); }
        if entries.is_empty() { return Err(PlaylistError::Empty); }
        Ok(Self { entries })
    }
    /// Only resolve an explicitly selected entry from the current snapshot.
    pub fn stream(&self, id: &str) -> Option<&str> {
        self.entries.iter().find(|e| e.channel.id == id).map(|e| e.url.as_str())
    }
    pub fn adjacent(&self,id:&str,forward:bool)->Option<&str> {
        let i=self.entries.iter().position(|e|e.channel.id==id)?;
        let n=self.entries.len();
        let next=if forward { (i+1)%n } else { (i+n-1)%n };
        Some(self.entries[next].channel.id.as_str())
    }
    pub fn tvg_id(&self,id:&str)->Option<&str> {
        self.entries.iter().find(|e| e.channel.id == id).and_then(|e| e.tvg_id.as_deref())
    }
}
impl Provider for IptvPlaylist {
    fn channel_group(&self,id:&str)->Option<&str>{self.entries.iter().find(|e|e.channel.id==id).and_then(|e|e.group.as_deref())}
    fn channels(&self)->Result<Vec<Channel>,ProviderError>{Ok(self.entries.iter().map(|e|e.channel.clone()).collect())}
    fn series_page(&self,_:&str,_:Option<&str>)->Result<SeriesPage,ProviderError>{Err(ProviderError::NotConfigured)}
    fn episodes(&self,_:&str)->Result<Vec<Episode>,ProviderError>{Err(ProviderError::NotConfigured)}
    // Import does not certify third-party rights. Playback uses the explicit user-supplied
    // URL; the server remains responsible for authorization.
    fn entitlement(&self,_:&Selection)->Result<Access,ProviderError>{Ok(Access::Unknown)}
}
#[cfg(test)]
mod tests {
    use super::*;
    fn parse(s:&str)->Result<IptvPlaylist,PlaylistError>{IptvPlaylist::parse(s.as_bytes(),7)}
    #[test] fn extended_m3u_unicode_and_quoted_commas() {
        let p=parse("\u{feff}#EXTM3U\r\n#EXTINF:-1 tvg-id=\"news\" group-title=\"A,B\",Новости, мир\r\nhttps://example.invalid/live.m3u8?k=abc%2Fdef\r\n").unwrap();
        let c=p.channels().unwrap();
        assert_eq!(c[0].title,"Новости, мир");
        assert_eq!(p.tvg_id(&c[0].id),Some("news"));
        assert_eq!(p.channel_group(&c[0].id),Some("A,B"));
        assert_eq!(crate::catalog_wire::response(&p,0,"","")["items"][0]["group"],"A,B");
        assert_eq!(p.stream(&c[0].id),Some("https://example.invalid/live.m3u8?k=abc%2Fdef"));
        assert!(p.stream("iptv:8:0").is_none());
    }
    #[test] fn rejects_hls_manifest_and_custom_headers() {
        for s in ["#EXTM3U\n#EXT-X-VERSION:3\n#EXTINF:4,\nhttps://example.invalid/seg.ts",
                  "#EXTM3U\n#EXTINF:-1,X\n#EXTVLCOPT:http-user-agent=x\nhttps://example.invalid/live"] {
            assert_eq!(parse(s).err(),Some(PlaylistError::Unsupported));
        }
    }
    #[test] fn rejects_invalid_and_unsupported_urls() {
        for u in ["http://example.invalid/live","file:///tmp/x","javascript:alert(1)","https://u:p@example.invalid/live","https://example.invalid/live|User-Agent=x","https://example.invalid/#x","/relative"] {
            assert!(parse(&format!("#EXTM3U\n#EXTINF:-1,X\n{u}")).is_err());
        }
    }
    #[test] fn rejects_incomplete_and_empty_lists() {
        for s in ["#EXTM3U","#EXTM3U\n#EXTINF:-1,X","#EXTM3U\nhttps://example.invalid/x","no header","\u{feff}#EXTM3U\n#EXTINF:-1,\nhttps://example.invalid/x"] {
            assert!(parse(s).is_err());
        }
    }
    #[test] fn adjacent_wraps_and_rejects_stale_id() {
        let p=parse("#EXTM3U\n#EXTINF:-1,A\nhttps://example.invalid/a\n#EXTINF:-1,B\nhttps://example.invalid/b").unwrap();
        assert_eq!(p.adjacent("iptv:7:0",true),Some("iptv:7:1"));
        assert_eq!(p.adjacent("iptv:7:0",false),Some("iptv:7:1"));
        assert_eq!(p.adjacent("iptv:7:1",true),Some("iptv:7:0"));
        assert_eq!(p.adjacent("iptv:8:0",true),None);
    }
    #[test] fn bounded_import() {
        assert_eq!(IptvPlaylist::parse(&vec![0;MAX_PLAYLIST_BYTES+1],0).err(),Some(PlaylistError::TooLarge));
        let s=format!("#EXTM3U\n{}", "#EXTINF:-1,X\nhttps://example.invalid/x\n".repeat(MAX_CHANNELS+1));
        assert_eq!(parse(&s).err(),Some(PlaylistError::TooManyChannels));
    }
    #[test] fn bundled_playlist_has_123_valid_channels() {
        let p=IptvPlaylist::parse(include_bytes!("../../app/src/main/assets/KinoLite_RU_123.m3u"),123).unwrap();
        let channels=p.channels().unwrap();
        assert_eq!(channels.len(),123);
        assert_eq!(channels[0].title,"Первый канал");
        assert_eq!(channels[122].title,"Витебск");
        assert!(p.stream(&channels[0].id).unwrap().starts_with("https://"));
        assert_eq!(p.tvg_id(&channels[0].id),Some("ChannelOne.ru@HD"));
        let groups=channels.iter().map(|c|p.channel_group(&c.id).unwrap()).collect::<std::collections::HashSet<_>>();
        assert_eq!(groups.len(),10);
    }
    #[test] fn catalog_never_contains_stream_address() {
        let p=parse("#EXTM3U\n#EXTINF:-1,X\nhttps://example.invalid/live?secret=1").unwrap();
        let r=crate::catalog_wire::response(&p,0,"","").to_string();
        assert!(!r.contains("example.invalid")); assert!(!r.contains("secret"));
    }
}
