//! Test-only executable; never shipped in the APK.
use anyhow::{bail,Result};
fn main()->Result<()>{
    let a:Vec<String>=std::env::args().skip(1).collect();
    if a.len()!=5||a[0]!="--authorized"{bail!("loopback fixture required")}
    let peer:std::net::SocketAddr=a[3].parse()?;
    if !peer.ip().is_loopback(){bail!("loopback only")}
    let meta=std::fs::read(&a[1])?;
    let expected=std::fs::read(&a[4])?;
    kinolite_core::torrent_android::host_probe(meta,peer,expected,a[2].parse()?)
}
