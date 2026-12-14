//! Minimal domain model: only channels and series. No transport or provider secrets.
use std::collections::{HashMap, HashSet, VecDeque};

pub const MAX_CHANNELS: usize = 512;
pub const MAX_SERIES_PAGE: usize = 48;
pub const MAX_EPISODES: usize = 500;
pub const MAX_HISTORY: usize = 100;

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum Section { Channels, Series }

#[derive(Debug, Clone, PartialEq, Eq)]
pub struct Channel { pub id: String, pub title: String }
#[derive(Debug, Clone, PartialEq, Eq)]
pub struct Series { pub id: String, pub title: String }
#[derive(Debug, Clone, PartialEq, Eq)]
pub struct Episode { pub id: String, pub season: u32, pub number: u32, pub title: String }

#[derive(Debug, Clone, PartialEq, Eq)]
pub enum Selection {
    Channel { id: String },
    Episode { series_id: String, episode_id: String },
}

#[derive(Debug, Clone, PartialEq, Eq)]
pub enum CatalogError { TooManyItems, InvalidEntry, DuplicateId, DuplicateEpisodeNumber }

fn validate<'a>(items: impl Iterator<Item=(&'a str,&'a str)>, max: usize) -> Result<(),CatalogError> {
    let mut ids = HashSet::new();
    for (id,title) in items {
        if id.trim().is_empty() || id.len()>256 || title.trim().is_empty() || title.len()>1024 {
            return Err(CatalogError::InvalidEntry);
        }
        if ids.len() >= max { return Err(CatalogError::TooManyItems); }
        if !ids.insert(id) { return Err(CatalogError::DuplicateId); }
    }
    Ok(())
}

pub fn validate_channels(channels: &[Channel]) -> Result<(),CatalogError> {
    validate(channels.iter().map(|c| (c.id.as_str(),c.title.as_str())), MAX_CHANNELS)
}
pub fn validate_series_page(series: &[Series]) -> Result<(),CatalogError> {
    validate(series.iter().map(|s| (s.id.as_str(),s.title.as_str())), MAX_SERIES_PAGE)
}

#[derive(Debug, Default)]
pub struct ChannelList { items: Vec<Channel>, selected: Option<usize> }
impl ChannelList {
    /// Preserve channel focus by stable identifier on refresh.
    pub fn replace(&mut self, items: Vec<Channel>) -> Result<(),CatalogError> {
        validate_channels(&items)?;
        let current = self.selected();
        let new_index = current.and_then(|c| items.iter().position(|v| v.id == c.id))
            .or_else(|| if items.is_empty() { None } else { Some(0) });
        self.items = items; self.selected = new_index;
        Ok(())
    }
    pub fn selected(&self) -> Option<&Channel> { self.selected.and_then(|i| self.items.get(i)) }
    pub fn step(&mut self, forward: bool) -> Option<&Channel> {
        let n = self.items.len();
        if n == 0 { return None; }
        let i = self.selected.unwrap_or(0);
        self.selected = Some(if forward { (i+1)%n } else { (i+n-1)%n });
        self.selected()
    }
    pub fn select(&mut self, id: &str) -> Option<&Channel> {
        self.selected = Some(self.items.iter().position(|v| v.id==id)?);
        self.selected()
    }
}

/// Episodes from one series only, sorted in season/episode order.
/// No speculative fetching of the next episode.
#[derive(Debug)]
pub struct EpisodeList(Vec<Episode>);
impl EpisodeList {
    pub fn new(mut items: Vec<Episode>) -> Result<Self,CatalogError> {
        validate(items.iter().map(|e| (e.id.as_str(),e.title.as_str())),MAX_EPISODES)?;
        let mut numbers = HashSet::new();
        for e in &items {
            if e.number == 0 { return Err(CatalogError::InvalidEntry); }
            if !numbers.insert((e.season,e.number)) { return Err(CatalogError::DuplicateEpisodeNumber); }
        }
        items.sort_by_key(|e| (e.season,e.number));
        Ok(Self(items))
    }
    pub fn episodes(&self) -> &[Episode] { &self.0 }
    pub fn next(&self,id:&str) -> Option<&Episode> {
        let i=self.0.iter().position(|e| e.id==id)?;
        self.0.get(i+1)
    }
}

/// In-memory, bounded history. A completed episode is not resumed at its end.
/// Persistence and account separation belong to the Android layer.
#[derive(Debug, Default)]
pub struct History {
    positions: HashMap<(String,String),u64>,
    order: VecDeque<(String,String)>,
}
impl History {
    pub fn save(&mut self,series:&str,episode:&str,position_ms:u64,duration_ms:Option<u64>) {
        if series.trim().is_empty() || episode.trim().is_empty() || series.len()>256 || episode.len()>256 { return; }
        let key=(series.to_owned(),episode.to_owned());
        self.order.retain(|v| v!=&key);
        if position_ms==0 || duration_ms.is_some_and(|d| d>0 && position_ms>=d) {
            self.positions.remove(&key); return;
        }
        self.positions.insert(key.clone(),position_ms);
        self.order.push_back(key);
        while self.order.len()>MAX_HISTORY {
            if let Some(old)=self.order.pop_front() { self.positions.remove(&old); }
        }
    }
    pub fn resume(&self,series:&str,episode:&str)->u64 {
        self.positions.get(&(series.to_owned(),episode.to_owned())).copied().unwrap_or(0)
    }
    pub fn clear(&mut self) { self.positions.clear(); self.order.clear(); }
}

#[cfg(test)]
mod tests {
    use super::*;
    fn channel(id:&str)->Channel { Channel{id:id.into(),title:id.into()} }
    fn ep(id:&str,s:u32,n:u32)->Episode { Episode{id:id.into(),season:s,number:n,title:id.into()} }
    #[test] fn channels_wrap_and_keep_focus() {
        let mut c=ChannelList::default();
        assert!(c.step(true).is_none());
        c.replace(vec![channel("a"),channel("b")]).unwrap();
        assert_eq!(c.step(false).unwrap().id,"b");
        c.replace(vec![channel("b"),channel("a")]).unwrap();
        assert_eq!(c.selected().unwrap().id,"b");
        assert_eq!(c.step(true).unwrap().id,"a");
        c.replace(vec![]).unwrap(); assert!(c.selected().is_none());
    }
    #[test] fn invalid_refresh_does_not_replace_catalog() {
        let mut c=ChannelList::default(); c.replace(vec![channel("a")]).unwrap();
        assert_eq!(c.replace(vec![channel("b"),channel("b")]),Err(CatalogError::DuplicateId));
        assert_eq!(c.selected().unwrap().id,"a");
        assert!(c.select("missing").is_none()); assert_eq!(c.selected().unwrap().id,"a");
    }
    #[test] fn series_page_is_bounded() {
        let rows=(0..=MAX_SERIES_PAGE).map(|i| Series{id:i.to_string(),title:"Series".into()}).collect::<Vec<_>>();
        assert_eq!(validate_series_page(&rows),Err(CatalogError::TooManyItems));
    }
    #[test] fn next_episode_crosses_season_and_stops() {
        let l=EpisodeList::new(vec![ep("c",2,1),ep("b",1,2),ep("a",1,1)]).unwrap();
        assert_eq!(l.next("a").unwrap().id,"b");
        assert_eq!(l.next("b").unwrap().id,"c");
        assert!(l.next("c").is_none());
        assert!(l.next("unknown").is_none());
    }
    #[test] fn duplicate_number_rejected() {
        assert_eq!(EpisodeList::new(vec![ep("a",1,1),ep("b",1,1)]).unwrap_err(),CatalogError::DuplicateEpisodeNumber);
    }
    #[test] fn history_evicts_oldest_and_clears_completed() {
        let mut h=History::default();
        for n in 0..=MAX_HISTORY {h.save("s",&n.to_string(),42,Some(100));}
        assert_eq!(h.resume("s","0"),0);
        assert_eq!(h.resume("s","1"),42);
        h.save("s","1",100,Some(100)); assert_eq!(h.resume("s","1"),0);
        h.clear(); assert_eq!(h.resume("s","2"),0);
    }
}
