# Experimental librqbit read/seek probe (HOST COMPILE + LOOPBACK READ/SEEK PASS)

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

## Local synthetic fixture
```sh
python3 experiments/torrent-spike/make_fixture.py /tmp/kinolite-fixture
```
The generator creates a 30-second H.264/AAC test pattern and tone (CC0), a single-file private BEP-3 descriptor, and a hash manifest. Its announce URL deliberately points to loopback port 18080; there is no public torrent source. A local tracker and seeder still need to be provisioned for a complete network test. See acceptance loopback seed result below. Host generation and ffprobe passed: 640x360, 30 seconds, 3002699 bytes, 46 pieces; output hashes vary with FFmpeg version. The next test must compare read/seek bytes against the original and ensure the first read precedes completion. Exact pinned 9.1.0 upstream docs were not accessible during this pass; related upstream 9.0.1 and 9.1.0 API search results are not a substitute for compiling the exact crate.

## Acceptance loopback seed
A test-only TCP peer serves our synthetic fixture on 127.0.0.1 with a dynamically allocated port. The spike accepts a loopback peer and reference video, disables tracker communication for that run, and checks both read ranges against original bytes and requires incomplete download at first read. `local_seed_test.py` invokes the compiled binary and verifies its marker. This tests the real host torrent backend, not Android playback. CI will run the experiment independently from the APK. No public tracker is contacted by the fixture path. Test status: PASS — [CI](https://github.com/redkin111-create/Kinolite-rs/actions/runs/49373468358), compiled exact pinned librqbit 9.1.0. Fixture 3,002,565 bytes; read_first=65536, partial_progress=65536, seek_offset=1501282, read_after_seek=6046; FIXTURE_BYTES_PASS. Android build of this separate crate and playback are NOT tested.
