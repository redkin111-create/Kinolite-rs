//! Compact, selected-file piece envelope. No eviction of verified pieces.
use anyhow::{bail,Context,Result};
use librqbit::{ManagedTorrentShared,TorrentMetadata,storage::{BoxStorageFactory,StorageFactory,StorageFactoryExt,TorrentStorage}};
use std::{fs::{File,OpenOptions},io::{Read,Seek,SeekFrom,Write},path::{Path,PathBuf},sync::Mutex};

pub(crate) const MAX_FILE:u64=2*1024*1024*1024;
pub(crate) const MAX_LAYOUT:u64=32*1024*1024*1024;
pub(crate) const MAX_PIECE:u64=4*1024*1024;
pub(crate) const MIN_PIECE:u64=16*1024;
pub(crate) const MAX_PIECES:u64=50_000;

#[derive(Clone,Copy,Debug,PartialEq,Eq)]
pub(crate) struct Envelope { pub start:u64,pub end:u64 }
impl Envelope {
    pub fn new(offset:u64,len:u64,total:u64,piece:u64)->Result<Self>{
        if !(MIN_PIECE..=MAX_PIECE).contains(&piece)||!piece.is_power_of_two()||
            total==0||total>MAX_LAYOUT||total.div_ceil(piece)>MAX_PIECES||
            len<=1||len>MAX_FILE||offset.checked_add(len).filter(|end|*end<=total).is_none(){
            bail!("unsupported selected-file layout")
        }
        let start=offset/piece*piece;
        let end=(offset+len).div_ceil(piece).checked_mul(piece).context("piece envelope")?.min(total);
        if end<=start||end-start>MAX_FILE+2*MAX_PIECE{bail!("selected-file budget")}
        Ok(Self{start,end})
    }
    pub fn size(self)->u64{self.end-self.start}
    fn translate(self,file:Span,offset:u64,len:usize)->Result<u64>{
        let len=u64::try_from(len)?;
        if offset.checked_add(len).filter(|end|*end<=file.len).is_none(){bail!("file range")}
        if len==0{return Ok(0)}
        let start=file.start.checked_add(offset).context("offset")?;
        let end=start.checked_add(len).context("end")?;
        if start<self.start||end>self.end{bail!("outside selected-file cache")}
        Ok(start-self.start)
    }
}
#[derive(Clone,Copy)]
struct Span { start:u64,len:u64 }
#[derive(Clone)]
pub(crate) struct CompactFactory { pub path:PathBuf,pub selected:usize,pub expected:Envelope }
impl StorageFactory for CompactFactory {
    type Storage=CompactStorage;
    fn create(&self,_shared:&ManagedTorrentShared,metadata:&TorrentMetadata)->Result<CompactStorage>{
        let mut spans=Vec::new();let mut total=0u64;
        for fi in metadata.file_infos.iter(){
            if spans.len()>=128||fi.offset_in_torrent!=total{bail!("file layout")}
            spans.push(Span{start:total,len:fi.len});
            total=total.checked_add(fi.len).context("total")?;
        }
        let selected=spans.get(self.selected).context("selected file")?;
        let envelope=Envelope::new(selected.start,selected.len,total,metadata.lengths().default_piece_length() as u64)?;
        if envelope!=self.expected{bail!("layout changed")}
        Ok(CompactStorage{path:self.path.clone(),spans,envelope,file:Mutex::new(None)})
    }
    fn clone_box(&self)->BoxStorageFactory{self.clone().boxed()}
}

pub(crate) struct CompactStorage {
    path:PathBuf,spans:Vec<Span>,envelope:Envelope,file:Mutex<Option<File>>,
}
impl CompactStorage {
    fn open(&self)->Result<()>{
        let mut slot=self.file.lock().map_err(|_|anyhow::anyhow!("cache lock"))?;
        if slot.is_some(){bail!("cache already open")}
        // Do not set_len: a fresh cache starts empty, so initial hash checks fail
        // cheaply. No huge sparse offsets even if adjacent files are large.
        *slot=Some(OpenOptions::new().read(true).write(true).create_new(true).open(&self.path)?);
        Ok(())
    }
    fn offset(&self,file_id:usize,offset:u64,len:usize)->Result<u64>{
        self.envelope.translate(*self.spans.get(file_id).context("file id")?,offset,len)
    }
}
impl TorrentStorage for CompactStorage {
    fn init(&mut self,_shared:&ManagedTorrentShared,_metadata:&TorrentMetadata)->Result<()>{self.open()}
    fn pread_exact(&self,file_id:usize,offset:u64,buf:&mut[u8])->Result<()>{
        let at=self.offset(file_id,offset,buf.len())?;
        if buf.is_empty(){return Ok(())}
        let mut slot=self.file.lock().map_err(|_|anyhow::anyhow!("cache lock"))?;
        let file=slot.as_mut().context("cache closed")?;
        file.seek(SeekFrom::Start(at))?;file.read_exact(buf)?;Ok(())
    }
    fn pwrite_all(&self,file_id:usize,offset:u64,buf:&[u8])->Result<()>{
        let at=self.offset(file_id,offset,buf.len())?;
        if buf.is_empty(){return Ok(())}
        let mut slot=self.file.lock().map_err(|_|anyhow::anyhow!("cache lock"))?;
        let file=slot.as_mut().context("cache closed")?;
        file.seek(SeekFrom::Start(at))?;file.write_all(buf)?;Ok(())
    }
    fn ensure_file_length(&self,file_id:usize,length:u64)->Result<()>{
        if self.spans.get(file_id).context("file id")?.len!=length{bail!("file length changed")}
        // Logical length belongs to the torrent metadata. Actual writes alone grow cache.
        Ok(())
    }
    fn remove_file(&self,_file_id:usize,_filename:&Path)->Result<()>{Ok(())}
    fn remove_directory_if_empty(&self,_path:&Path)->Result<()>{Ok(())}
    fn take(&self)->Result<Box<dyn TorrentStorage>>{
        let file=self.file.lock().map_err(|_|anyhow::anyhow!("cache lock"))?.take().context("cache closed")?;
        Ok(Box::new(Self{path:self.path.clone(),spans:self.spans.clone(),envelope:self.envelope,file:Mutex::new(Some(file))}))
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    #[test] fn exact_and_boundary_envelopes(){
        let p=MIN_PIECE;
        assert_eq!(Envelope::new(p,2*p,5*p,p).unwrap(),Envelope{start:p,end:3*p});
        assert_eq!(Envelope::new(p+3,p,5*p,p).unwrap(),Envelope{start:p,end:3*p});
        assert_eq!(Envelope::new(p+3,p,2*p+5,p).unwrap(),Envelope{start:p,end:2*p+5});
    }
    #[test] fn bounded_large_season(){
        let p=MAX_PIECE;let total=8*MAX_FILE;
        let e=Envelope::new(6*MAX_FILE+23,MAX_FILE,total,p).unwrap();
        assert_eq!(e.size(),MAX_FILE+p);
        assert!(Envelope::new(0,MAX_FILE+1,total,p).is_err());
        assert!(Envelope::new(0,100,MAX_LAYOUT+1,p).is_err());
        assert!(Envelope::new(0,100,MAX_LAYOUT,MIN_PIECE).is_err());
    }
    #[test] fn rejects_overflow_and_piece_sizes(){
        for piece in [0,1,MIN_PIECE+1,MAX_PIECE+1]{assert!(Envelope::new(0,100,1000,piece).is_err());}
        assert!(Envelope::new(u64::MAX,10,1024,MIN_PIECE).is_err());
        assert!(Envelope::new(999,10,1000,MIN_PIECE).is_err());
    }
    #[test] fn translation_never_exceeds_envelope(){
        let e=Envelope{start:16,end:48};
        assert_eq!(e.translate(Span{start:0,len:25},16,9).unwrap(),0);
        assert_eq!(e.translate(Span{start:25,len:50},0,23).unwrap(),9);
        assert!(e.translate(Span{start:0,len:25},15,1).is_err());
        assert!(e.translate(Span{start:25,len:50},23,1).is_err());
        assert!(e.translate(Span{start:25,len:50},49,2).is_err());
    }
    #[test] fn compact_io_and_transfer_ownership(){
        let dir=tempfile::tempdir().unwrap();
        let storage=CompactStorage{path:dir.path().join("cache"),spans:vec![Span{start:0,len:20},Span{start:20,len:40}],envelope:Envelope{start:16,end:48},file:Mutex::new(None)};
        storage.open().unwrap();
        let mut data=[0;4];assert!(storage.pread_exact(0,16,&mut data).is_err());
        storage.pwrite_all(0,16,b"abcd").unwrap();
        storage.pwrite_all(1,0,b"efgh").unwrap();
        assert!(storage.pwrite_all(1,28,b"x").is_err());
        assert_eq!(std::fs::metadata(&storage.path).unwrap().len(),8);
        let active=storage.take().unwrap();
        assert!(storage.pread_exact(1,0,&mut data).is_err());
        active.pread_exact(0,16,&mut data).unwrap();assert_eq!(&data,b"abcd");
        active.pread_exact(1,0,&mut data).unwrap();assert_eq!(&data,b"efgh");
        assert!(active.ensure_file_length(1,41).is_err());
    }
}
