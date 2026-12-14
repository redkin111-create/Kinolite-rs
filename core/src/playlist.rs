//! Bounded extended M3U import. No fetching, credentials, or implicit playback.
use serde_json::{json, Value};
use std::collections::HashSet;
const MAX_BYTES:usize=1024*1024;
const MAX_CHANNELS:usize=512;
fn tvg_id(attributes:&str)->String {
    let mut quoted=false;
    let mut begin=0;
    for (i,c) in attributes.char_indices().chain(std::iter::once((attributes.len(),' '))) {
        if c=='"' {quoted=!quoted;}
        if c.is_whitespace()&&!quoted {
            let token=&attributes[begin..i];
            if let Some(raw)=token.strip_prefix("tvg-id=") {
                let value=raw.strip_prefix('"').and_then(|v|v.strip_suffix('"')).unwrap_or(raw);
                if !value.trim().is_empty()&&value.len()<=256&&!value.chars().any(|c|c.is_control()||c=='"') {return value.to_owned();}
                return String::new();
            }
            begin=i+c.len_utf8();
        }
    }
    String::new()
}
pub fn parse(input:&str)->Value {
    if input.len()>MAX_BYTES { return json!({"status":"too_large"}); }
    let mut lines=input.trim_start_matches('\u{feff}').lines();
    if !lines.next().is_some_and(|s| s.trim()=="#EXTM3U" || s.trim().starts_with("#EXTM3U ")) {
        return json!({"status":"invalid_playlist"});
    }
    let mut pending:Option<(String,String)>=None;
    let mut rows=Vec::new();
    let mut seen=HashSet::new();
    let mut rejected=0usize;
    for raw in lines {
        let line=raw.trim();
        if line.is_empty(){continue;}
        if line.starts_with("#EXT-X-") {return json!({"status":"not_channel_playlist"});}
        if let Some(info)=line.strip_prefix("#EXTINF:") {
            if pending.take().is_some(){rejected+=1;}
            // Find first comma outside quoted attributes; title may contain commas.
            let mut quoted=false;
            let separator=info.char_indices().find_map(|(i,c)|{
                if c=='"' {quoted=!quoted;}
                if c==',' && !quoted {Some(i)} else {None}
            });
            pending=separator.map(|i|(info[i+1..].trim().to_owned(),tvg_id(&info[..i])))
                .filter(|(s,_)| !s.is_empty() && s.len()<=1024 && !s.chars().any(char::is_control));
            if pending.is_none(){rejected+=1;}
        } else if line.starts_with('#') {
            if line.starts_with("#EXTVLCOPT") || line.starts_with("#KODIPROP") || line.starts_with("#EXTHTTP") {
                if pending.take().is_some(){rejected+=1;}
            }
        } else if let Some((title,id))=pending.take() {
            if !line.starts_with("https://") || line.len()>4096 || line.chars().any(|c|c.is_control()||c.is_whitespace()) || line.contains('|') {
                rejected+=1; continue;
            }
            let path=line.split(['?','#']).next().unwrap_or("").to_ascii_lowercase();
            let kind=if path.ends_with(".m3u8") {"hls"} else if path.ends_with(".mpd") {"dash"} else if path.ends_with(".ts") || path.ends_with(".mp4") {"progressive"} else {rejected+=1;continue;};
            if !seen.insert(line) {rejected+=1;continue;}
            if rows.len()>=MAX_CHANNELS {return json!({"status":"too_many_channels"});}
            rows.push(json!({"title":title,"url":line,"kind":kind,"tvg_id":id}));
        } else {rejected+=1;}
    }
    if pending.is_some(){rejected+=1;}
    if rows.is_empty(){return json!({"status":"no_supported_channels"});}
    json!({"status":"ok","items":rows,"rejected":rejected})
}
#[cfg(test)]
mod tests {
    use super::*;
    #[test] fn utf8_bom_and_quoted_commas() {
        let v=parse("\u{feff}#EXTM3U\r\n#EXTINF:-1 group-title=\"A,B\",Новости, эфир\r\nhttps://example.org/a.m3u8?x=1\r\n");
        assert_eq!(v["status"],"ok"); assert_eq!(v["items"][0]["title"],"Новости, эфир");
        assert_eq!(v["items"][0]["kind"],"hls");
    }
    #[test] fn rejects_hls_manifest() {assert_eq!(parse("#EXTM3U\n#EXT-X-VERSION:3\n#EXTINF:5,\nhttps://example.org/a.ts")["status"],"not_channel_playlist");}
    #[test] fn no_insecure_or_unknown() {
        assert_eq!(parse("#EXTM3U\n#EXTINF:-1,A\nhttp://example.org/a.m3u8\n#EXTINF:-1,B\nhttps://example.org/a")["status"],"no_supported_channels");
    }
    #[test] fn duplicate_and_bad_row_are_counted() {
        let v=parse("#EXTM3U\n#EXTINF:-1,A\nhttps://example.org/a.mpd\n#EXTINF:-1,B\nhttps://example.org/a.mpd\n#EXTINF:-1,C\nhttps://example.org/c.ts");
        assert_eq!(v["items"].as_array().unwrap().len(),2); assert_eq!(v["rejected"],1);
    }
    #[test] fn rejects_custom_options() {assert_eq!(parse("#EXTM3U\n#EXTINF:-1,A\n#KODIPROP:inputstream.adaptive.license_key=abc\nhttps://example.org/a.mpd")["status"],"no_supported_channels");}
    #[test] fn exact_guide_id() {
        let v=parse("#EXTM3U\n#EXTINF:-1 group-title=\"not tvg-id=fake\" tvg-id=\"real.id\",A\nhttps://example.org/a.m3u8\n#EXTINF:-1,B\nhttps://example.org/b.m3u8");
        assert_eq!(v["items"][0]["tvg_id"],"real.id");
        assert_eq!(v["items"][1]["tvg_id"],"");
    }
    #[test] fn limits() {
        assert_eq!(parse(&"x".repeat(MAX_BYTES+1))["status"],"too_large");
        let s=(0..513).fold("#EXTM3U\n".to_owned(),|a,i|a+&format!("#EXTINF:-1,A\nhttps://example.org/{i}.m3u8\n"));
        assert_eq!(parse(&s)["status"],"too_many_channels");
    }
}
