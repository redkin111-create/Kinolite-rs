//! Small optional EPG window: no full guide cache, no invented programmes.
pub const MAX_PROGRAMMES: usize = 96;
#[derive(Debug, Clone, PartialEq, Eq)]
pub struct Programme {
    pub title: String,
    pub start: i64,
    pub end: i64,
}
#[derive(Debug, PartialEq, Eq)]
pub enum GuideError { TooMany, Invalid, Overlap }
#[derive(Debug, PartialEq, Eq)]
pub struct NowNext {
    pub current: Option<Programme>,
    pub next: Option<Programme>,
}
/// Seconds since Unix epoch, end exclusive. Gaps are not filled with guesses.
pub fn now_next(mut programmes: Vec<Programme>, now: i64) -> Result<NowNext, GuideError> {
    if programmes.len() > MAX_PROGRAMMES { return Err(GuideError::TooMany); }
    if programmes.iter().any(|p| p.start < 0 || p.end <= p.start ||
        p.title.trim().is_empty() || p.title.len()>1024) { return Err(GuideError::Invalid); }
    programmes.sort_unstable_by_key(|p| p.start);
    if programmes.windows(2).any(|p| p[0].end > p[1].start) {
        return Err(GuideError::Overlap);
    }
    let current = programmes.iter().find(|p| p.start<=now && now<p.end).cloned();
    let next = programmes.into_iter().find(|p| p.start>now);
    Ok(NowNext { current, next })
}

#[cfg(test)]
mod tests {
    use super::*;
    fn p(title:&str,start:i64,end:i64)->Programme { Programme{title:title.into(),start,end} }
    #[test] fn exact_boundary_and_sort() {
        let r=now_next(vec![p("b",20,30),p("a",10,20)],20).unwrap();
        assert_eq!(r.current,Some(p("b",20,30))); assert_eq!(r.next,None);
    }
    #[test] fn gap_and_future() {
        let r=now_next(vec![p("a",10,20),p("b",30,40)],25).unwrap();
        assert_eq!(r.current,None); assert_eq!(r.next,Some(p("b",30,40)));
    }
    #[test] fn current_and_next() {
        let r=now_next(vec![p("b",20,30),p("a",10,20)],15).unwrap();
        assert_eq!(r.current,Some(p("a",10,20))); assert_eq!(r.next,Some(p("b",20,30)));
    }
    #[test] fn empty_and_expired() {
        assert_eq!(now_next(vec![],20).unwrap(),NowNext{current:None,next:None});
        assert_eq!(now_next(vec![p("a",10,20)],20).unwrap(),NowNext{current:None,next:None});
    }
    #[test] fn invalid_and_overlap() {
        assert_eq!(now_next(vec![p("a",10,10)],10),Err(GuideError::Invalid));
        assert_eq!(now_next(vec![p(" ",10,20)],10),Err(GuideError::Invalid));
        assert_eq!(now_next(vec![p("a",10,25),p("b",20,30)],20),Err(GuideError::Overlap));
    }
    #[test] fn bounded() {
        assert_eq!(now_next(vec![p("a",10,20);MAX_PROGRAMMES+1],15),Err(GuideError::TooMany));
    }
}
