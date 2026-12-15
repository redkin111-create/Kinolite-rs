//! One foreground torrent session; JNI only returns bounded metadata and read chunks.
use anyhow::{bail, Context, Result};
#[cfg(target_os = "android")]
use jni::{JNIEnv, objects::{JByteArray,JClass,JString},sys::{jbyteArray,jint,jlong,jstring}};
use librqbit::{AddTorrent,AddTorrentOptions,AddTorrentResponse,Session,SessionOptions};
use serde_json::{json,Value};
use std::{io::SeekFrom,path::{Path,PathBuf},net::SocketAddr,sync::{Arc,Mutex,atomic::{AtomicBool,AtomicU64,Ordering},mpsc},time::Duration};
use tokio::{io::{AsyncReadExt,AsyncSeekExt},sync::mpsc as async_mpsc,time::{sleep,timeout}};

const MAX_META:usize=1024*1024;
const MAX_MAGNET:usize=8192;
use crate::torrent_storage::{CompactFactory,Envelope,MAX_FILE,MAX_LAYOUT,MIN_PIECE,MAX_PIECE,MAX_PIECES};
use librqbit::storage::StorageFactoryExt;
const MARGIN:u64=256*1024*1024;
const CHUNK:usize=64*1024;
const WAIT:Duration=Duration::from_secs(12);
static SLOT:Mutex<Option<Arc<Control>>>=Mutex::new(None);
static NEXT:AtomicU64=AtomicU64::new(1);
enum Source {
    Descriptor(Vec<u8>),
    Magnet(String),
}
fn validate_magnet(raw:&str)->Result<()> {
    if raw.len()>MAX_MAGNET||!raw.starts_with("magnet:?")||raw.chars().any(|c|c.is_control()||c.is_whitespace()){bail!("invalid magnet")}
    let uri=url::Url::parse(raw)?;
    if uri.scheme()!="magnet"||!uri.path().is_empty()||uri.fragment().is_some()||uri.host().is_some(){bail!("invalid magnet")}
    let mut hash=false;let mut trackers=std::collections::HashSet::new();
    for (key,value) in uri.query_pairs(){
        match key.as_ref(){
            "xt"=>{
                let h=value.strip_prefix("urn:btih:").context("invalid magnet")?;
                if hash||h.len()!=40||!h.bytes().all(|b|b.is_ascii_hexdigit()&&!b.is_ascii_uppercase()){bail!("invalid magnet")}
                hash=true;
            },
            "tr"=>{
                if value.len()>1024||value.chars().any(|c|c.is_control()||c.is_whitespace()){bail!("invalid magnet tracker")}
                let tracker=url::Url::parse(&value)?;
                if !matches!(tracker.scheme(),"https"|"udp")||tracker.host().is_none()||!tracker.username().is_empty()||tracker.password().is_some()||tracker.fragment().is_some()||tracker.port()==Some(0)||(tracker.scheme()=="udp"&&tracker.port().is_none()){bail!("invalid magnet tracker")}
                if !trackers.insert(value.into_owned())||trackers.len()>8{bail!("invalid magnet tracker count")}
            },
            _=>bail!("invalid magnet field")
        }
    }
    if !hash||trackers.is_empty(){bail!("invalid magnet")}
    Ok(())
}
enum Command {
    Select(usize),
    Read(u64,usize,std::time::Instant,mpsc::SyncSender<Option<Vec<u8>>>),
}
struct Control {
    id:u64, cancel:AtomicBool, finished:AtomicBool,
    status:Mutex<Value>, tx:async_mpsc::Sender<Command>,
}
impl Control {
    fn status(&self,value:Value){if let Ok(mut s)=self.status.lock(){*s=value}}
    fn cancelled(&self)->bool{self.cancel.load(Ordering::Acquire)}
}
fn get(id:i64)->Option<Arc<Control>>{
    if id<=0{return None}
    SLOT.lock().ok()?.as_ref().filter(|c|c.id==id as u64).cloned()
}
async fn cancelled(c:&Control){while !c.cancelled(){sleep(Duration::from_millis(50)).await}}
async fn bounded<F:std::future::Future>(c:&Control,f:F)->Result<F::Output>{
    tokio::select!{biased;
        _=cancelled(c)=>bail!("cancelled"),
        r=timeout(WAIT,f)=>Ok(r.context("timeout")?),
    }
}
async fn command(c:&Control,rx:&mut async_mpsc::Receiver<Command>)->Option<Command>{
    tokio::select!{biased;_=cancelled(c)=>None,r=rx.recv()=>r}
}
fn validate_dir(root:&Path)->Result<()> {
    std::fs::create_dir_all(root)?;
    if std::fs::symlink_metadata(root)?.file_type().is_symlink(){bail!("unsafe cache")}
    // One session owns this private directory. Recover only its own stale temp dirs.
    for e in std::fs::read_dir(root)?{
        let e=e?;
        if e.file_name().to_string_lossy().starts_with("session-")&&e.file_type()?.is_dir(){std::fs::remove_dir_all(e.path())?;}
    }
    Ok(())
}
async fn run(c:&Control,rx:&mut async_mpsc::Receiver<Command>,source:Source,root:PathBuf,fixture_peer:Option<SocketAddr>)->Result<()>{
    validate_dir(&root)?;
    let dir=tempfile::Builder::new().prefix("session-").tempdir_in(&root)?;
    let session=bounded(c,Session::new_with_opts(dir.path().to_path_buf(),SessionOptions{
        dht:None,listen:None,persistence:None,fastresume:false,
        disable_local_service_discovery:true,peer_limit:Some(12),disable_trackers:fixture_peer.is_some(),
        ..Default::default()
    })).await??;
    let result=serve(c,rx,source,&session,dir.path(),fixture_peer).await;
    session.stop().await;
    drop(session);
    dir.close().context("cache cleanup")?;
    result
}
async fn serve(c:&Control,rx:&mut async_mpsc::Receiver<Command>,source:Source,session:&Arc<Session>,dir:&Path,fixture_peer:Option<SocketAddr>)->Result<()>{
    let magnet=matches!(&source,Source::Magnet(_));
    let input=match source{
        Source::Descriptor(meta)=>AddTorrent::from_bytes(meta),
        Source::Magnet(uri)=>{
            c.status(json!({"state":"metadata"}));
            AddTorrent::from_url(uri)
        },
    };
    let response=bounded(c,session.add_torrent(input,Some(AddTorrentOptions{
        list_only:true,output_folder:Some(dir.to_str().context("cache path")?.to_owned()),initial_peers:fixture_peer.map(|p|vec![p]),..Default::default()
    }))).await??;
    let AddTorrentResponse::ListOnly(list)=response else{bail!("metadata")};
    if list.torrent_bytes.is_empty()||list.torrent_bytes.len()>MAX_META{bail!("metadata limit")}
    let meta=list.torrent_bytes.clone();
    let initial_peers=if let Some(peer)=fixture_peer{Some(vec![peer])}else if magnet{Some(list.seen_peers.iter().copied().take(64).collect())}else{None};
    let piece=list.info.lengths().default_piece_length() as u64;
    if !(MIN_PIECE..=MAX_PIECE).contains(&piece)||!piece.is_power_of_two()||list.info.lengths().total_pieces() as u64>MAX_PIECES{bail!("unsupported layout")}
    let mut total=0u64;let mut files=Vec::new();let mut count=0usize;let mut large_video=false;
    for (i,f) in list.info.iter_file_details().enumerate(){
        count+=1;
        if count>128||f.symlink_path.is_some(){bail!("unsupported layout")}
        let offset=total;total=total.checked_add(f.len).context("size")?;
        if total>MAX_LAYOUT{bail!("torrent layout exceeds 32 GiB")}
        let components=f.filename.to_vec();
        if components.is_empty()||components.iter().any(|s|s.is_empty()||s=="."||s==".."||s.contains('/')||s.contains('\\')||s.contains(':')||s.chars().any(char::is_control)){bail!("unsafe path")}
        let name=f.filename.to_string();
        let lower=name.to_ascii_lowercase();
        if !f.attrs().padding&&f.len>1&&name.len()<=1024&&[".mp4",".mkv",".webm",".ts"].iter().any(|ext|lower.ends_with(*ext)){
            if f.len<=MAX_FILE{files.push((i,f.len,name,offset));}else{large_video=true;}
        }
    }
    if files.is_empty(){if large_video{bail!("video exceeds 2 GiB")}else{bail!("no video files")}}
    // Use the ordinary filesystem backend for the previously accepted <=2 GiB layout.
    // Large seasons get one compact cache of the selected file's complete piece envelope.
    let compact=total>MAX_FILE;
    let available=fs2::available_space(dir)?;
    files.retain(|(_,len,_,offset)|{
        let budget=if compact{Envelope::new(*offset,*len,total,piece).ok().map(|e|e.size())}else{Some(total)};
        budget.is_some_and(|size|available>=size.saturating_add(MARGIN))
    });
    if files.is_empty(){bail!("insufficient disk space")}
    c.status(json!({"state":"choose","total":total,"compact":compact,"files":files.iter().map(|(i,len,name,_)|json!({"index":i,"size":len,"name":name})).collect::<Vec<_>>()}));
    let selection_deadline=tokio::time::Instant::now()+Duration::from_secs(180);
    let selected=loop{
        match tokio::time::timeout_at(selection_deadline,command(c,rx)).await.context("selection timeout")?{
            Some(Command::Select(i))=>break i,
            Some(Command::Read(_,_,_,reply))=>{let _=reply.send(None);},
            None=>return Ok(()),
        }
    };
    let (_,size,_,offset)=files.iter().find(|(i,_,_,_)|*i==selected).context("invalid selection")?;
    let size=*size;
    let envelope=Envelope::new(*offset,size,total,piece)?;
    let budget=if compact{envelope.size()}else{total};
    if fs2::available_space(dir)?<budget.saturating_add(MARGIN){bail!("insufficient disk space")}
    let storage_factory=if compact{Some(CompactFactory{path:dir.join("selected-cache.bin"),selected,expected:envelope}.boxed())}else{None};
    c.status(json!({"state":"connecting"}));
    let response=bounded(c,session.add_torrent(AddTorrent::from_bytes(meta),Some(AddTorrentOptions{
        only_files:Some(vec![selected]),output_folder:Some(dir.to_str().context("cache path")?.to_owned()),peer_limit:Some(12),initial_peers,storage_factory,..Default::default()
    }))).await??;
    let handle=response.into_handle().context("missing handle")?;
    bounded(c,handle.wait_until_initialized()).await??;
    let mut stream=bounded(c,handle.clone().stream(selected)).await??;
    let mut position=0u64;
    let mut read_error=false;
    let publish=|read_error:bool|{
        let stats=handle.stats();
        let (peers,seeders,rate)=stats.live.as_ref().map(|live|{
            let peer=&live.snapshot.peer_stats;
            (Some(peer.live),Some(peer.live_seeders),Some(live.download_speed.as_bytes()))
        }).unwrap_or((None,None,None));
        c.status(json!({"state":"ready","size":size,"progress":stats.progress_bytes,
            "peers":peers,"seeders":seeders,"bytes_per_second":rate,"read_error":read_error}));
    };
    publish(false);
    let mut last_check=std::time::Instant::now();
    loop{
        if last_check.elapsed()>=Duration::from_secs(2){
            if fs2::available_space(dir)?<MARGIN/2{bail!("insufficient disk space")}
            last_check=std::time::Instant::now();
        }
        let cmd=match timeout(Duration::from_secs(1),command(c,rx)).await{
            Ok(cmd)=>cmd,
            Err(_)=>{publish(read_error);continue},
        };
        match cmd{
            Some(Command::Select(_))=>{},
            Some(Command::Read(at,len,deadline,reply))=>{
                if std::time::Instant::now()>=deadline{let _=reply.send(None);continue}
                let remaining=deadline.saturating_duration_since(std::time::Instant::now());
                let result=timeout(remaining,async{
                    if at>size||len==0||len>CHUNK{bail!("range")}
                    if at==size{return Ok(Vec::new())}
                    if position!=at{
                        bounded(c,stream.seek(SeekFrom::Start(at))).await??;
                        position=at;
                    }
                    let mut buf=vec![0u8;len.min((size-at) as usize)];
                    let got=bounded(c,stream.read(&mut buf)).await??;
                    position=position.checked_add(got as u64).context("position")?;
                    if got==0{bail!("unexpected eof")}
                    buf.truncate(got);Ok::<Vec<u8>,anyhow::Error>(buf)
                }).await.context("read deadline").and_then(|r|r);
                read_error=result.is_err();
                if read_error{position=u64::MAX;}
                publish(read_error);
                let _=reply.send(result.ok());
            },
            None=>break,
        }
    }
    Ok(())
}
fn start(source:Source,root:PathBuf,fixture_peer:Option<SocketAddr>)->Result<u64>{
    if fixture_peer.is_some_and(|p|!p.ip().is_loopback()){bail!("fixture peer")}
    if !root.is_absolute(){bail!("invalid input")}
    match &source{
        Source::Descriptor(meta) if meta.is_empty()||meta.len()>MAX_META=>bail!("invalid input"),
        Source::Magnet(raw)=>validate_magnet(raw)?,
        _=>{},
    }
    let mut slot=SLOT.lock().map_err(|_|anyhow::anyhow!("session lock"))?;
    if slot.as_ref().is_some_and(|c|!c.finished.load(Ordering::Acquire)){bail!("session busy")}
    let (tx,mut rx)=async_mpsc::channel(4);
    let id=NEXT.fetch_add(1,Ordering::Relaxed);
    let c=Arc::new(Control{id,cancel:AtomicBool::new(false),finished:AtomicBool::new(false),
        status:Mutex::new(json!({"state":"loading"})),tx});
    let worker=c.clone();
    std::thread::Builder::new().name("kinolite-torrent".into()).spawn(move||{
        let result=std::panic::catch_unwind(std::panic::AssertUnwindSafe(||->Result<()>{
            let runtime=tokio::runtime::Builder::new_multi_thread().worker_threads(2).enable_all().build()?;
            runtime.block_on(run(&worker,&mut rx,source,root,fixture_peer))
        }));
        let state=if worker.cancelled(){json!({"state":"stopped"})}else{match result{
            Ok(Ok(()))=>json!({"state":"stopped"}),
            Ok(Err(e))=>{
                // Only expose controlled messages, never tracker addresses or paths.
                let message=match e.to_string().as_str(){
                    "torrent layout exceeds 32 GiB"=>"layout_too_large","video exceeds 2 GiB"=>"too_large","insufficient disk space"=>"disk",
                    "metadata limit"=>"metadata_limit","no video files"=>"no_video","timeout"|"selection timeout"=>"timeout","unsafe path"|"unsupported layout"=>"invalid_layout",
                    _=>"torrent_error",
                };
                json!({"state":"error","code":message})
            },
            Err(_)=>json!({"state":"error","code":"torrent_error"}),
        }};
        worker.status(state);worker.finished.store(true,Ordering::Release);
    })?;
    *slot=Some(c);Ok(id)
}
#[cfg(target_os = "android")]
#[no_mangle]
pub extern "system" fn Java_org_kinolite_probe_TorrentNative_start(mut env:JNIEnv,_:JClass,bytes:JByteArray,root:JString)->jlong{
    std::panic::catch_unwind(std::panic::AssertUnwindSafe(||{
        if env.get_array_length(&bytes).ok()? as usize>MAX_META{return None}
        let meta=env.convert_byte_array(&bytes).ok()?;
        let root:String=env.get_string(&root).ok()?.into();
        start(Source::Descriptor(meta),PathBuf::from(root),None).ok().map(|id|id as jlong)
    })).ok().flatten().unwrap_or(0)
}
#[cfg(target_os = "android")]
#[no_mangle]
pub extern "system" fn Java_org_kinolite_probe_TorrentNative_startMagnet(mut env:JNIEnv,_:JClass,uri:JString,root:JString)->jlong{
    std::panic::catch_unwind(std::panic::AssertUnwindSafe(||{
        let uri:String=env.get_string(&uri).ok()?.into();
        let root:String=env.get_string(&root).ok()?.into();
        start(Source::Magnet(uri),PathBuf::from(root),None).ok().map(|id|id as jlong)
    })).ok().flatten().unwrap_or(0)
}
#[cfg(target_os = "android")]
#[no_mangle]
pub extern "system" fn Java_org_kinolite_probe_TorrentNative_status(env:JNIEnv,_:JClass,id:jlong)->jstring{
    std::panic::catch_unwind(std::panic::AssertUnwindSafe(||{
        let c=get(id)?;let s=c.status.lock().ok()?.to_string();
        env.new_string(s).ok().map(|s|s.into_raw())
    })).ok().flatten().unwrap_or(std::ptr::null_mut())
}
#[cfg(target_os = "android")]
#[no_mangle]
pub extern "system" fn Java_org_kinolite_probe_TorrentNative_select(_:JNIEnv,_:JClass,id:jlong,index:jint)->jint{
    if index<0{return 0}
    get(id).filter(|c|!c.cancelled()&&!c.finished.load(Ordering::Acquire))
        .map_or(0,|c|if c.tx.try_send(Command::Select(index as usize)).is_ok(){1}else{0})
}
#[cfg(target_os = "android")]
#[no_mangle]
pub extern "system" fn Java_org_kinolite_probe_TorrentNative_read(env:JNIEnv,_:JClass,id:jlong,at:jlong,len:jint)->jbyteArray{
    std::panic::catch_unwind(std::panic::AssertUnwindSafe(||{
        if at<0||len<=0||len as usize>CHUNK{return None}
        let data=read_chunk(id,at as u64,len as usize)?;
        env.byte_array_from_slice(&data).ok().map(|a|a.into_raw())
    })).ok().flatten().unwrap_or(std::ptr::null_mut())
}
#[cfg(target_os = "android")]
#[no_mangle]
pub extern "system" fn Java_org_kinolite_probe_TorrentNative_stop(_:JNIEnv,_:JClass,id:jlong){
    if let Some(c)=get(id){c.cancel.store(true,Ordering::Release);}
}

fn read_chunk(id:i64,at:u64,len:usize)->Option<Vec<u8>>{
    if len==0||len>CHUNK{return None}
    let c=get(id)?;if c.cancelled()||c.finished.load(Ordering::Acquire){return None}
    let (tx,rx)=mpsc::sync_channel(1);
    let deadline=std::time::Instant::now()+WAIT+WAIT+Duration::from_secs(1);
    c.tx.try_send(Command::Read(at,len,deadline,tx)).ok()?;
    loop{
        if c.cancelled()||std::time::Instant::now()>=deadline{return None}
        match rx.recv_timeout(Duration::from_millis(50)){
            Ok(data)=>return data,
            Err(mpsc::RecvTimeoutError::Disconnected)=>return None,
            Err(mpsc::RecvTimeoutError::Timeout)=>{},
        }
    }
}

#[cfg(feature="torrent-host-test")]
pub fn host_probe(meta:Vec<u8>,peer:SocketAddr,expected:Vec<u8>,file_id:usize)->Result<()>{
    host_probe_source(Source::Descriptor(meta),peer,expected,file_id)
}
#[cfg(feature="torrent-host-test")]
fn fixture_magnet(hash:&str)->String{
    // Trackers are disabled in fixture sessions; the only supplied peer is loopback.
    format!("magnet:?xt=urn:btih:{hash}&tr=udp%3A%2F%2F127.0.0.1%3A1")
}
#[cfg(feature="torrent-host-test")]
pub fn host_probe_magnet(hash:&str,peer:SocketAddr,expected:Vec<u8>,file_id:usize)->Result<()>{
    host_probe_source(Source::Magnet(fixture_magnet(hash)),peer,expected,file_id)
}
#[cfg(feature="torrent-host-test")]
pub fn host_probe_reject_magnet(hash:&str,peer:SocketAddr)->Result<()>{
    let root=tempfile::tempdir()?;
    let id=start(Source::Magnet(fixture_magnet(hash)),root.path().to_path_buf(),Some(peer))? as i64;
    let c=get(id).context("session")?;
    let until=std::time::Instant::now()+Duration::from_secs(30);
    let rejected=loop{
        let state=c.status.lock().map_err(|_|anyhow::anyhow!("status lock"))?.clone();
        if state["state"]=="error"{break true}
        if state["state"]=="choose"||state["state"]=="ready"||state["state"]=="stopped"||std::time::Instant::now()>=until{break false}
        std::thread::sleep(Duration::from_millis(30));
    };
    c.cancel.store(true,Ordering::Release);
    let deadline=std::time::Instant::now()+Duration::from_secs(15);
    while !c.finished.load(Ordering::Acquire)&&std::time::Instant::now()<deadline{std::thread::sleep(Duration::from_millis(50));}
    if !rejected||!c.finished.load(Ordering::Acquire)||std::fs::read_dir(root.path())?.next().is_some(){bail!("magnet rejection or cleanup failed")}
    println!("MAGNET_REJECTION_CLEANUP_PASS");
    Ok(())
}
#[cfg(feature="torrent-host-test")]
fn host_probe_source(source:Source,peer:SocketAddr,expected:Vec<u8>,file_id:usize)->Result<()>{
    let root=tempfile::tempdir()?;
    let id=start(source,root.path().to_path_buf(),Some(peer))? as i64;
    let c=get(id).context("session")?;
    fn wait(c:&Control,wanted:&str)->Result<Value>{
        let until=std::time::Instant::now()+Duration::from_secs(30);
        loop{
            let state=c.status.lock().map_err(|_|anyhow::anyhow!("status lock"))?.clone();
            if state["state"]==wanted{return Ok(state)}
            if state["state"]=="error"||state["state"]=="stopped"||std::time::Instant::now()>=until{bail!("state {}: {}",wanted,state)}
            std::thread::sleep(Duration::from_millis(30));
        }
    }
    let outcome=(||->Result<()>{
        let selection=wait(&c,"choose")?;
        let compact=selection["compact"].as_bool().unwrap_or(false);
        c.tx.try_send(Command::Select(file_id)).map_err(|_|anyhow::anyhow!("select"))?;
        let ready=wait(&c,"ready")?;
        let size=ready["size"].as_u64().context("size")?;
        if expected.len() as u64!=size{bail!("reference size")}
        let first=read_chunk(id,0,CHUNK).context("first read")?;
        if first.is_empty()||first.as_slice()!=&expected[..first.len()]{bail!("first mismatch")}
        let progress=c.status.lock().map_err(|_|anyhow::anyhow!("status"))?["progress"].as_u64().context("progress")?;
        if progress>=size{bail!("download completed before first read")}
        let offset=size/2;
        let second=read_chunk(id,offset,CHUNK).context("seek read")?;
        if second.is_empty()||second.as_slice()!=&expected[offset as usize..offset as usize+second.len()]{bail!("seek mismatch")}
        if compact{
            let dirs=std::fs::read_dir(root.path())?.collect::<std::io::Result<Vec<_>>>()?;
            if dirs.len()!=1||!dirs[0].file_type()?.is_dir(){bail!("unexpected compact cache directory")}
            let entries=std::fs::read_dir(dirs[0].path())?.collect::<std::io::Result<Vec<_>>>()?;
            if entries.len()!=1||entries[0].file_name()!="selected-cache.bin"||!entries[0].file_type()?.is_file(){bail!("unselected files materialized")}
            let length=entries[0].metadata()?.len();
            if length==0||length>size.saturating_add(2*MAX_PIECE){bail!("compact cache bound")}
            println!("COMPACT_CACHE_BOUND_PASS cache_bytes={} selected_bytes={}",length,size);
        }
        // Exercise cancellation while the selected source remains active.
        c.cancel.store(true,Ordering::Release);
        if read_chunk(id,0,1).is_some(){bail!("read after stop")}
        println!("FIXTURE_BYTES_PASS actor partial_progress={} of {} first={} seek={} after={}",progress,size,first.len(),offset,second.len());
        Ok(())
    })();
    c.cancel.store(true,Ordering::Release);
    let deadline=std::time::Instant::now()+Duration::from_secs(15);
    while !c.finished.load(Ordering::Acquire)&&std::time::Instant::now()<deadline{std::thread::sleep(Duration::from_millis(50));}
    if !c.finished.load(Ordering::Acquire){bail!("stop timeout")}
    if std::fs::read_dir(root.path())?.next().is_some(){bail!("cache residue")}
    outcome?;
    println!("ACTOR_STOP_CLEANUP_PASS");
    Ok(())
}

#[cfg(test)]
mod magnet_policy_tests {
    use super::*;
    const HASH:&str="0123456789abcdef0123456789abcdef01234567";
    fn input(extra:&str)->String{
        format!("magnet:?xt=urn:btih:{HASH}&tr=https%3A%2F%2Ftracker.example%2Fannounce{extra}")
    }
    #[test] fn canonical_v1(){
        assert!(validate_magnet(&input("")).is_ok());
        assert!(validate_magnet(&input("&tr=udp%3A%2F%2Ftracker.example%3A6969")).is_ok());
    }
    #[test] fn reject_external_sources_and_credentials(){
        for extra in ["&xs=https%3A%2F%2Fexample.invalid%2Fa","&tr=file%3A%2F%2F%2Fetc%2Fx","&tr=https%3A%2F%2Fu%3Ap%40tracker.example%2Fannounce","&tr=udp%3A%2F%2Ftracker.example","&tr=https%3A%2F%2Ftracker.example%3A0","&tr=https%3A%2F%2Ftracker.example%2Fannounce","&dn=Film","#fragment"]{
            assert!(validate_magnet(&input(extra)).is_err(),"{extra}");
        }
    }
    #[test] fn require_single_normalized_hash_and_tracker(){
        assert!(validate_magnet(&format!("magnet:?xt=urn:btih:{HASH}")).is_err());
        assert!(validate_magnet(&input(&format!("&xt=urn:btih:{HASH}"))).is_err());
        assert!(validate_magnet(&input("").replace(HASH,&HASH.to_uppercase())).is_err());
        assert!(validate_magnet(&input("").replace(HASH,"abc")).is_err());
        assert!(validate_magnet(&input(&format!("&tr={}","a".repeat(MAX_MAGNET)))).is_err());
    }
}
