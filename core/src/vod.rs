//! Small, provider-independent VOD catalogue contract. No network or bundled releases.
//! A metadata match is never proof of a playable stream.
use std::collections::HashSet;

pub const MAX_PAGE: usize = 48;
pub const MAX_RELEASES: usize = 32;
pub const MAX_QUERY_BYTES: usize = 512;

#[derive(Clone, Debug, PartialEq, Eq, Hash)]
pub enum WorkId {
    Movie(String),
    Episode { series: String, season: u32, episode: u32 },
}
#[derive(Clone, Debug, PartialEq, Eq)]
pub struct Work {
    pub id: WorkId,
    pub title: String,
    pub year: Option<u16>,
    pub description: String,
    pub poster_https: Option<String>,
}
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum Language { Russian, Other, Unknown }
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum Availability { Unknown, NoPeers, Peers(u32) }
#[derive(Clone, Debug, PartialEq, Eq)]
pub struct Release {
    pub id: String,
    pub work: WorkId,
    pub label: String,
    pub file_bytes: u64,
    pub resolution: Option<u16>,
    pub audio: Language,
    pub availability: Availability,
    pub license: String,
}
#[derive(Clone, Debug, PartialEq, Eq)]
pub enum IndexError { Invalid, NotConfigured, Network, Unsupported, TooMany }
pub trait MetadataProvider {
    fn search(&self, query: &str, cursor: Option<&str>) -> Result<(Vec<Work>,Option<String>),IndexError>;
}
pub trait ReleaseIndex {
    fn releases(&self, work: &WorkId) -> Result<Vec<Release>,IndexError>;
    // Resolution of the torrent descriptor belongs to a separately verified adapter.
    // The catalogue itself never exposes magnets or arbitrary stream URLs.
}
pub struct UnconfiguredIndex;
impl ReleaseIndex for UnconfiguredIndex {
    fn releases(&self,_:&WorkId)->Result<Vec<Release>,IndexError>{Err(IndexError::NotConfigured)}
}
fn field(s:&str, max:usize)->bool {
    !s.trim().is_empty() && s.len()<=max && !s.chars().any(char::is_control)
}
fn valid_id(id:&WorkId)->bool {
    match id {
        WorkId::Movie(id)=>field(id,256),
        WorkId::Episode{series,episode,..}=>field(series,256)&&*episode>0,
    }
}
pub fn validate_query(q:&str)->Result<(),IndexError>{
    if field(q,MAX_QUERY_BYTES){Ok(())}else{Err(IndexError::Invalid)}
}
pub fn validate_page(items:&[Work],cursor:Option<&str>,previous:Option<&str>)->Result<(),IndexError>{
    if items.len()>MAX_PAGE{return Err(IndexError::TooMany)}
    if cursor.is_some_and(|c|!field(c,2048)||Some(c)==previous){return Err(IndexError::Invalid)}
    let mut ids=HashSet::new();
    for w in items {
        if !valid_id(&w.id)||!ids.insert(&w.id)||!field(&w.title,1024)||w.description.len()>8192
            ||w.poster_https.as_ref().is_some_and(|raw| {
                raw.len()>4096 || raw.chars().any(|c|c.is_control()||c.is_whitespace()) ||
                !raw.starts_with("https://") || url::Url::parse(raw).map_or(true,|u|
                    u.scheme()!="https"||u.host_str().is_none()||!u.username().is_empty()
                    ||u.password().is_some()||u.fragment().is_some())
            }) {return Err(IndexError::Invalid)}
    }
    Ok(())
}
/// Order only records returned by a verified adapter. Unknown language is not Russian.
pub fn rank_releases(work:&WorkId,mut rows:Vec<Release>,budget:u64,max_height:u16)->Result<Vec<Release>,IndexError>{
    if !valid_id(work)||budget==0||max_height==0{return Err(IndexError::Invalid)}
    if rows.len()>MAX_RELEASES{return Err(IndexError::TooMany)}
    let mut ids=HashSet::new();
    for r in &rows {
        if &r.work!=work||!field(&r.id,256)||!ids.insert(&r.id)||!field(&r.label,1024)
            ||!field(&r.license,2048)||r.file_bytes==0||r.resolution==Some(0)
            ||r.availability==Availability::Peers(0){return Err(IndexError::Invalid)}
    }
    rows.retain(|r|r.file_bytes<=budget&&r.resolution.map_or(true,|h|h<=max_height)
        &&r.availability!=Availability::NoPeers);
    rows.sort_by_key(|r|(
        match r.audio{Language::Russian=>0,Language::Unknown=>1,Language::Other=>2},
        match r.availability{Availability::Peers(_)=>0,_=>1},
        std::cmp::Reverse(r.resolution.unwrap_or(0)),
        r.file_bytes,
    ));
    Ok(rows)
}

#[cfg(test)]
mod tests {
    use super::*;
    fn row(id:&str,audio:Language,bytes:u64,quality:u16)->Release {
        Release{id:id.into(),work:WorkId::Movie("fixture".into()),label:id.into(),file_bytes:bytes,
            resolution:Some(quality),audio,availability:Availability::Unknown,license:"Synthetic fixture".into()}
    }
    #[test] fn russian_first_and_device_budget(){
        let id=WorkId::Movie("fixture".into());
        let rows=vec![row("other",Language::Other,10,720),row("ru",Language::Russian,20,720),
            row("large",Language::Russian,500,720),row("hd",Language::Russian,20,1080)];
        let r=rank_releases(&id,rows,100,720).unwrap();
        assert_eq!(r.iter().map(|r|r.id.as_str()).collect::<Vec<_>>(),vec!["ru","other"]);
    }
    #[test] fn rejects_duplicate_and_wrong_episode(){
        let id=WorkId::Movie("fixture".into());
        let r=row("one",Language::Unknown,20,720);
        assert_eq!(rank_releases(&id,vec![r.clone(),r.clone()],100,720),Err(IndexError::Invalid));
        assert_eq!(rank_releases(&WorkId::Episode{series:"s".into(),season:1,episode:2},vec![r],100,720),Err(IndexError::Invalid));
    }
    #[test] fn unconfigured_is_not_a_fake_catalogue(){
        assert_eq!(UnconfiguredIndex.releases(&WorkId::Movie("fixture".into())),Err(IndexError::NotConfigured));
    }
    #[test] fn page_cursor_and_https(){
        let mut w=Work{id:WorkId::Movie("fixture".into()),title:"Русский заголовок".into(),
            year:None,description:String::new(),poster_https:Some("https://example.invalid/poster".into())};
        assert!(validate_page(&[w.clone()],Some("next"),None).is_ok());
        assert_eq!(validate_page(&[w.clone()],Some("same"),Some("same")),Err(IndexError::Invalid));
        w.poster_https=Some("http://example.invalid/x".into());
        assert_eq!(validate_page(&[w],None,None),Err(IndexError::Invalid));
        assert!(validate_query("кино").is_ok());
        assert!(validate_query(" ").is_err());
    }
}
