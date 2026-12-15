//! Test-only executable; never shipped in the APK.
use anyhow::{bail,Result};
fn main()->Result<()>{
    let a:Vec<String>=std::env::args().skip(1).collect();
    if a.len()!=5{bail!("loopback fixture required")}
    let peer:std::net::SocketAddr=a[3].parse()?;
    if !peer.ip().is_loopback(){bail!("loopback only")}
    match a[0].as_str(){
        "--authorized"=>kinolite_core::torrent_android::host_probe(std::fs::read(&a[1])?,peer,std::fs::read(&a[4])?,a[2].parse()?),
        "--authorized-magnet"=>kinolite_core::torrent_android::host_probe_magnet(&a[1],peer,std::fs::read(&a[4])?,a[2].parse()?),
        "--reject-magnet"=>kinolite_core::torrent_android::host_probe_reject_magnet(&a[1],peer),
        _=>bail!("loopback fixture required"),
    }
}
