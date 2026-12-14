//! Bounded catalogue responses. Never return credentials or playback addresses.
use crate::catalog::{validate_channels, validate_series_page, EpisodeList};
use crate::provider::{Provider, ProviderError};
use serde_json::{json, Value};

const MAX_QUERY: usize = 512;
const MAX_CURSOR: usize = 2048;

fn error(code: &str) -> Value { json!({"status":code,"items":[]}) }
fn provider_error(e: ProviderError) -> Value {
    error(match e {
        ProviderError::NotConfigured => "not_configured",
        ProviderError::SignInRequired => "sign_in_required",
        ProviderError::AccessDenied => "access_denied",
        ProviderError::Network => "network",
        ProviderError::Unsupported => "unsupported",
        ProviderError::InvalidResponse => "invalid_response",
    })
}
pub fn response(p: &dyn Provider, kind: i32, arg: &str, cursor: &str) -> Value {
    if arg.len() > MAX_QUERY || cursor.len() > MAX_CURSOR { return error("invalid_request"); }
    match kind {
        0 => match p.channels() {
            Ok(items) if validate_channels(&items).is_ok() => json!({"status":"ok","items":items.iter().map(|c|json!({"id":c.id,"title":c.title,"group":p.channel_group(&c.id).unwrap_or("")})).collect::<Vec<_>>()}),
            Ok(_) => error("invalid_response"),
            Err(e) => provider_error(e),
        },
        1 => match p.series_page(arg, if cursor.is_empty() {None} else {Some(cursor)}) {
            Ok(page) if validate_series_page(&page.items).is_ok()
                && page.next_cursor.as_ref().map_or(true,|c| !c.is_empty() && c.len() <= MAX_CURSOR && c != cursor) =>
                json!({"status":"ok","items":page.items.iter().map(|s|json!({"id":s.id,"title":s.title})).collect::<Vec<_>>(),"next_cursor":page.next_cursor}),
            Ok(_) => error("invalid_response"),
            Err(e) => provider_error(e),
        },
        2 if !arg.trim().is_empty() && arg.len()<=256 => match p.episodes(arg) {
            Ok(items) => match EpisodeList::new(items) {
                Ok(list) => json!({"status":"ok","items":list.episodes().iter().map(|e|json!({"id":e.id,"title":e.title,"season":e.season,"number":e.number})).collect::<Vec<_>>()}),
                Err(_) => error("invalid_response"),
            },
            Err(e) => provider_error(e),
        },
        3 if !arg.trim().is_empty() && arg.len()<=256 => {
            let now=match cursor.parse::<i64>() { Ok(t) if t>=0 => t, _ => return error("invalid_request") };
            match p.programmes(arg,now) {
                Ok(items) => match crate::epg::now_next(items,now) {
                    Ok(guide) => {
                        let encode=|p:crate::epg::Programme| json!({"title":p.title,"start":p.start,"end":p.end});
                        json!({"status":"ok","items":[],"current":guide.current.map(encode),"next":guide.next.map(encode)})
                    },
                    Err(_) => error("invalid_response"),
                },
                Err(e) => provider_error(e),
            }
        },
        _ => error("invalid_request"),
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::{Access,catalog::{Channel,Series,Episode,Selection},provider::{Unconfigured,SeriesPage}};
    struct Fixture;
    impl Provider for Fixture {
        fn channels(&self)->Result<Vec<Channel>,ProviderError>{Ok(vec![Channel{id:"c".into(),title:"Канал".into()}])}
        fn series_page(&self,_:&str,_:Option<&str>)->Result<SeriesPage,ProviderError>{Ok(SeriesPage{items:vec![Series{id:"s".into(),title:"Сериал".into()}],next_cursor:Some("next".into())})}
        fn episodes(&self,_:&str)->Result<Vec<Episode>,ProviderError>{Ok(vec![Episode{id:"b".into(),season:2,number:1,title:"Вторая".into()},Episode{id:"a".into(),season:1,number:1,title:"Первая".into()}])}
        fn entitlement(&self,_:&Selection)->Result<Access,ProviderError>{Ok(Access::Denied)}
    }
    #[test] fn missing_provider_never_creates_rows() {
        for kind in 0..3 {
            let r=response(&Unconfigured,kind,"s","");
            assert_eq!(r["status"],"not_configured"); assert_eq!(r["items"].as_array().unwrap().len(),0);
        }
    }
    #[test] fn valid_catalogues_preserve_unicode_and_order() {
        assert_eq!(response(&Fixture,0,"","")["items"][0]["title"],"Канал");
        assert_eq!(response(&Fixture,1,"","")["next_cursor"],"next");
        assert_eq!(response(&Fixture,2,"s","")["items"][0]["id"],"a");
    }
    #[test] fn guide_request_is_explicit_and_unconfigured() {
        assert_eq!(response(&Unconfigured,3,"c","123")["status"],"not_configured");
        assert_eq!(response(&Fixture,3,"c","123")["status"],"unsupported");
        assert_eq!(response(&Fixture,3,"c","oops")["status"],"invalid_request");
    }
    #[test] fn rejects_cursor_loop_and_invalid_request() {
        assert_eq!(response(&Fixture,1,"","next")["status"],"invalid_response");
        assert_eq!(response(&Fixture,2,"","")["status"],"invalid_request");
        assert_eq!(response(&Fixture,7,"","")["status"],"invalid_request");
        assert_eq!(response(&Fixture,1,&"a".repeat(513),"")["status"],"invalid_request");
    }
}
