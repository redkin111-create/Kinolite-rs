//! Manual host/NDK experiment only. Does not ship in the APK.
//! Use a .torrent for a small file you have permission to share.
use anyhow::{bail, Context, Result};
use librqbit::{AddTorrent, AddTorrentOptions, AddTorrentResponse, Session, SessionOptions};
use std::{io::SeekFrom, path::Path, time::Duration};
use tokio::{io::{AsyncReadExt,AsyncSeekExt},time::timeout};

const META_MAX:u64=1024*1024;
const TOTAL_MAX:u64=256*1024*1024;
const DISK_MARGIN:u64=128*1024*1024;
const READ_MAX:usize=64*1024;
const DEADLINE:Duration=Duration::from_secs(30);

#[tokio::main(flavor="multi_thread",worker_threads=2)]
async fn main()->Result<()> {
    let args:Vec<String>=std::env::args().skip(1).collect();
    if (args.len()!=3&&args.len()!=5)||args[0]!="--authorized" {
        bail!("usage: kinolite-torrent-spike --authorized <local .torrent> <file index> [loopback peer reference.mp4]");
    }
    let file_id:usize=args[2].parse().context("invalid file index")?;
    let path=Path::new(&args[1]);
    let input=std::fs::File::open(path)?;
    if !input.metadata()?.is_file(){bail!("regular file required")}
    let mut meta=Vec::new();
    std::io::Read::read_to_end(&mut std::io::Read::take(input,META_MAX+1),&mut meta)?;
    if meta.is_empty()||meta.len() as u64>META_MAX{bail!("descriptor size")}
    let fixture=if args.len()==5 {
        let peer:std::net::SocketAddr=args[3].parse().context("test peer")?;
        if !peer.ip().is_loopback() {bail!("fixture peer must be loopback")}
        let expected=std::fs::read(&args[4])?;
        if expected.len() as u64>TOTAL_MAX {bail!("reference size")}
        Some((peer,expected))
    } else {None};
    let dir=tempfile::Builder::new().prefix("kinolite-spike-").tempdir()?;
    let session=timeout(DEADLINE,Session::new_with_opts(dir.path().to_path_buf(),SessionOptions{
        dht:None, listen:None, persistence:None, fastresume:false,
        disable_trackers:fixture.is_some(),
        disable_local_service_discovery:true, peer_limit:Some(12),
        ..Default::default()
    })).await.context("session timeout")??;
    // Keep the entire experiment bounded in time; stop even on read/seek failure.
    let outcome=timeout(Duration::from_secs(100),probe(&session,meta,file_id,dir.path(),fixture.as_ref())).await;
    session.stop().await;
    drop(session);
    dir.close().context("temporary storage cleanup failed")?;
    outcome.context("experiment deadline exceeded")??;
    Ok(())
}

async fn probe(session:&std::sync::Arc<Session>,meta:Vec<u8>,file_id:usize,dir:&Path,fixture:Option<&(std::net::SocketAddr,Vec<u8>)>)->Result<()> {
    let listed=timeout(DEADLINE,session.add_torrent(AddTorrent::from_bytes(meta.clone()),Some(AddTorrentOptions{
        list_only:true,..Default::default()
    }))).await.context("metadata timeout")??;
    let AddTorrentResponse::ListOnly(list)=listed else {bail!("unexpected metadata response")};
    // Bound the entire torrent, not just the selected file. This is intentionally
    // conservative until a custom rolling-cache implementation is validated.
    let mut total=0u64;let mut selected=None;let mut count=0usize;
    for (i,f) in list.info.iter_file_details().enumerate() {
        count+=1;
        if count>128||f.symlink_path.is_some(){bail!("unsupported file layout")}
        total=total.checked_add(f.len).context("size overflow")?;
        if total>TOTAL_MAX{bail!("torrent exceeds experiment budget")}
        let components=f.filename.to_vec();
        if components.is_empty()||components.iter().any(|c|
            c.is_empty()||c=="."||c==".."||c.contains('/')||c.contains('\\')||c.contains(':')||c.chars().any(char::is_control)
        ){bail!("unsafe file path")}
        if i==file_id {
            let name=f.filename.to_string().to_ascii_lowercase();
            if ![".mp4",".mkv",".webm",".ts"].iter().any(|ext|name.ends_with(*ext)){bail!("select a video file")}
            if f.len<2{bail!("empty file")}
            selected=Some(f.len);
        }
    }
    let size=selected.context("unknown file index")?;
    if fs2::available_space(dir)?<total.saturating_add(DISK_MARGIN){bail!("not enough disk space")}
    let response=timeout(DEADLINE,session.add_torrent(AddTorrent::from_bytes(meta),Some(AddTorrentOptions{
        only_files:Some(vec![file_id]),peer_limit:Some(12),
        initial_peers:fixture.map(|(peer,_)|vec![*peer]),..Default::default()
    }))).await.context("add timeout")??;
    let handle=response.into_handle().context("missing torrent handle")?;
    timeout(DEADLINE,handle.wait_until_initialized()).await.context("initialization timeout")??;
    let mut stream=timeout(DEADLINE,handle.clone().stream(file_id)).await.context("stream timeout")??;
    let mut buffer=vec![0u8;READ_MAX.min(size as usize)];
    let start=timeout(DEADLINE,stream.read(&mut buffer)).await.context("first read timeout")??;
    if start==0{bail!("unexpected EOF")}
    let progress=handle.stats().progress_bytes;
    if let Some((_,expected))=fixture {
        if expected.len() as u64!=size || buffer[..start]!=expected[..start] {bail!("first bytes mismatch")}
        if progress>=size {bail!("fixture already fully downloaded before first read")}
    }
    let offset=size/2;
    timeout(DEADLINE,stream.seek(SeekFrom::Start(offset))).await.context("seek timeout")??;
    let count=timeout(DEADLINE,stream.read(&mut buffer)).await.context("second read timeout")??;
    if count==0{bail!("unexpected EOF after seek")}
    if let Some((_,expected))=fixture {
        if buffer[..count]!=expected[offset as usize..offset as usize+count] {bail!("seek bytes mismatch")}
        println!("FIXTURE_BYTES_PASS partial_progress={} of {}",progress,size);
    }
    println!("read_first={} seek_offset={} read_after_seek={} selected_bytes={}",start,offset,count,size);
    // Not proof of video decoding or playback before full download.
    Ok(())
}
