//! One foreground torrent session; JNI only returns bounded metadata and read chunks.
use anyhow::{bail, Context, Result};
use jni::{JNIEnv, objects::{JByteArray,JClass,JString},sys::{jbyteArray,jint,jlong,jstring}};
use librqbit::{AddTorrent,AddTorrentOptions,AddTorrentResponse,Session,SessionOptions};
use serde_json::{json,Value};
use std::{io::SeekFrom,path::{Path,PathBuf},ptr,sync::{Arc,Mutex,atomic::{AtomicBool,AtomicU64,Ordering},mpsc},time::Duration};
use tokio::{io::{AsyncReadExt,AsyncSeekExt},sync::mpsc as async_mpsc,time::{sleep,timeout}};

const MAX_META:usize=1024*1024;
const MAX_TOTAL:u64=2*1024*1024*1024;
const MARGIN:u64=256*1024*1024;
const CHUNK:usize=64*1024;
const WAIT:Duration=Duration::from_secs(12);
static SLOT:Mutex<Option<Arc<Control>>>=Mutex::new(None);
static NEXT:AtomicU64=AtomicU64::new(1);
enum Command {
    Select(usize),
    Read(u64,usize,mpsc::SyncSender<Option<Vec<u8>>>),
}
struct Control {
    id:u64, cancel:AtomicBool, finished:AtomicBool,
    status:Mutex<Value>, tx:async_mpsc::Sender<Command>,
}
impl Control {
    fn status(&self,value:Value){if let Ok(mut s)=self.status.lock(){*s=value}}
    fn cancelled(&self)->bool{self.cancel.load(Ordering::Acquire)}
}
fn get(id:jlong)->Option<Arc<Control>>{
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
async fn run(c:&Control,rx:&mut async_mpsc::Receiver<Command>,meta:Vec<u8>,root:PathBuf)->Result<()>{
    validate_dir(&root)?;
    let dir=tempfile::Builder::new().prefix("session-").tempdir_in(&root)?;
    let session=bounded(c,Session::new_with_opts(dir.path().to_path_buf(),SessionOptions{
        dht:None,listen:None,persistence:None,fastresume:false,
        disable_local_service_discovery:true,peer_limit:Some(12),
        ..Default::default()
    })).await??;
    let result=serve(c,rx,meta,&session,dir.path()).await;
    session.stop().await;
    drop(session);
    dir.close().context("cache cleanup")?;
    result
}
async fn serve(c:&Control,rx:&mut async_mpsc::Receiver<Command>,meta:Vec<u8>,session:&Arc<Session>,dir:&Path)->Result<()>{
    let response=bounded(c,session.add_torrent(AddTorrent::from_bytes(meta.clone()),Some(AddTorrentOptions{
        list_only:true,..Default::default()
    }))).await??;
    let AddTorrentResponse::ListOnly(list)=response else{bail!("metadata")};
    let mut total=0u64;let mut files=Vec::new();let mut count=0usize;
    for (i,f) in list.info.iter_file_details().enumerate(){
        count+=1;
        if count>128||f.symlink_path.is_some(){bail!("unsupported layout")}
        total=total.checked_add(f.len).context("size")?;
        if total>MAX_TOTAL{bail!("torrent exceeds 2 GiB")}
        let components=f.filename.to_vec();
        if components.is_empty()||components.iter().any(|s|s.is_empty()||s=="."||s==".."||s.contains('/')||s.contains('\\')||s.contains(':')||s.chars().any(char::is_control)){bail!("unsafe path")}
        let name=f.filename.to_string();
        let lower=name.to_ascii_lowercase();
        if f.len>1&&name.len()<=1024&&[".mp4",".mkv",".webm",".ts"].iter().any(|ext|lower.ends_with(*ext)){
            files.push((i,f.len,name));
        }
    }
    if files.is_empty(){bail!("no video files")}
    if fs2::available_space(dir)?<total.saturating_add(MARGIN){bail!("insufficient disk space")}
    c.status(json!({"state":"choose","total":total,"files":files.iter().map(|(i,len,name)|json!({"index":i,"size":len,"name":name})).collect::<Vec<_>>()}));
    let selected=loop{
        match command(c,rx).await{
            Some(Command::Select(i))=>break i,
            Some(Command::Read(_,_,reply))=>{let _=reply.send(None);},
            None=>return Ok(()),
        }
    };
    let (_,size,_)=files.iter().find(|(i,_,_)|*i==selected).context("invalid selection")?;
    let size=*size;
    c.status(json!({"state":"connecting"}));
    let response=bounded(c,session.add_torrent(AddTorrent::from_bytes(meta),Some(AddTorrentOptions{
        only_files:Some(vec![selected]),peer_limit:Some(12),..Default::default()
    }))).await??;
    let handle=response.into_handle().context("missing handle")?;
    bounded(c,handle.wait_until_initialized()).await??;
    let mut stream=bounded(c,handle.clone().stream(selected)).await??;
    let mut position=0u64;
    c.status(json!({"state":"ready","size":size}));
    loop{
        match command(c,rx).await{
            Some(Command::Select(_))=>{},
            Some(Command::Read(at,len,reply))=>{
                let result=async{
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
                }.await;
                if result.is_err(){position=u64::MAX;}
                let _=reply.send(result.ok());
            },
            None=>break,
        }
    }
    Ok(())
}
fn start(meta:Vec<u8>,root:PathBuf)->Result<u64>{
    if meta.is_empty()||meta.len()>MAX_META||!root.is_absolute(){bail!("invalid input")}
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
            runtime.block_on(run(&worker,&mut rx,meta,root))
        }));
        let state=if worker.cancelled(){json!({"state":"stopped"})}else{match result{
            Ok(Ok(()))=>json!({"state":"stopped"}),
            Ok(Err(e))=>{
                // Only expose controlled messages, never tracker addresses or paths.
                let message=match e.to_string().as_str(){
                    "torrent exceeds 2 GiB"=>"too_large","insufficient disk space"=>"disk",
                    "no video files"=>"no_video","timeout"=>"timeout","unsafe path"|"unsupported layout"=>"invalid_layout",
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
#[no_mangle]
pub extern "system" fn Java_org_kinolite_probe_TorrentNative_start(mut env:JNIEnv,_:JClass,bytes:JByteArray,root:JString)->jlong{
    std::panic::catch_unwind(std::panic::AssertUnwindSafe(||{
        if env.get_array_length(&bytes).ok()? as usize>MAX_META{return None}
        let meta=env.convert_byte_array(&bytes).ok()?;
        let root:String=env.get_string(&root).ok()?.into();
        start(meta,PathBuf::from(root)).ok().map(|id|id as jlong)
    })).ok().flatten().unwrap_or(0)
}
#[no_mangle]
pub extern "system" fn Java_org_kinolite_probe_TorrentNative_status(env:JNIEnv,_:JClass,id:jlong)->jstring{
    std::panic::catch_unwind(std::panic::AssertUnwindSafe(||{
        let c=get(id)?;let s=c.status.lock().ok()?.to_string();
        env.new_string(s).ok().map(|s|s.into_raw())
    })).ok().flatten().unwrap_or(ptr::null_mut())
}
#[no_mangle]
pub extern "system" fn Java_org_kinolite_probe_TorrentNative_select(_:JNIEnv,_:JClass,id:jlong,index:jint)->jint{
    if index<0{return 0}
    get(id).filter(|c|!c.cancelled()&&!c.finished.load(Ordering::Acquire))
        .map_or(0,|c|if c.tx.try_send(Command::Select(index as usize)).is_ok(){1}else{0})
}
#[no_mangle]
pub extern "system" fn Java_org_kinolite_probe_TorrentNative_read(env:JNIEnv,_:JClass,id:jlong,at:jlong,len:jint)->jbyteArray{
    std::panic::catch_unwind(std::panic::AssertUnwindSafe(||{
        if at<0||len<=0||len as usize>CHUNK{return None}
        let c=get(id)?;if c.cancelled()||c.finished.load(Ordering::Acquire){return None}
        let (tx,rx)=mpsc::sync_channel(1);
        c.tx.try_send(Command::Read(at as u64,len as usize,tx)).ok()?;
        let deadline=std::time::Instant::now()+WAIT+WAIT+Duration::from_secs(1);
        loop{
            if c.cancelled()||std::time::Instant::now()>=deadline{return None}
            match rx.recv_timeout(Duration::from_millis(50)){
                Ok(Some(data))=>return env.byte_array_from_slice(&data).ok().map(|a|a.into_raw()),
                Ok(None)|Err(mpsc::RecvTimeoutError::Disconnected)=>return None,
                Err(mpsc::RecvTimeoutError::Timeout)=>{},
            }
        }
    })).ok().flatten().unwrap_or(ptr::null_mut())
}
#[no_mangle]
pub extern "system" fn Java_org_kinolite_probe_TorrentNative_stop(_:JNIEnv,_:JClass,id:jlong){
    if let Some(c)=get(id){c.cancel.store(true,Ordering::Release);}
}
