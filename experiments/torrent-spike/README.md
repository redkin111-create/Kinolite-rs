# Experimental librqbit read/seek probe (WRITTEN, NOT RUN)

Separate Cargo crate. It is not linked into KinoLite's core or Android APK. Uses the documented librqbit 9.1.0 API (rust-tls, no HTTP API or Web UI). Do not use a commercial film torrent without authorization.

Manual host run with a small, authorized local .torrent descriptor and explicit zero-based video file index:
```sh
cargo run --manifest-path experiments/torrent-spike/Cargo.toml --release -- --authorized /path/to/authorized-fixture.torrent 0
```
The sample refuses descriptors >1 MiB, total torrent payload >256 MiB, more than 128 files, symlinks, invalid file paths, nonvideo selection and insufficient free space. It uses a fresh temporary directory, limits peer count to 12, disables DHT/listener/persistence/local discovery, reads up to 64 KiB, seeks to the middle, reads again, stops and removes the temporary directory on normal/error completion. Tracker-based test requires an available seed. P2P may upload data; no claim that upload is disabled. A process kill can leave temp files. A total payload bound is NOT a tested quota or rolling disk cache. No code executes a torrent on app launch.

This probe does not decode video, confirm the first frame before the complete file downloads, or prove Android support. The next acceptance must compile and test exact dependencies, build ARM32/ARM64, verify real disk growth and shutdown, and replace the probe with a bounded cancellable JNI read/seek DataSource. No global cleartext, no external HTTP listener. Do not copy the CLI into production.

API references:
- https://docs.rs/librqbit/9.1.0/librqbit/struct.SessionOptions.html
- https://docs.rs/librqbit/9.1.0/librqbit/struct.AddTorrentOptions.html
- https://docs.rs/librqbit/9.1.0/librqbit/struct.ManagedTorrent.html
- https://docs.rs/crate/librqbit/9.1.0/features
