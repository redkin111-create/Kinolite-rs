#!/usr/bin/env python3
"""Prepare the pinned librqbit crate; fail closed if upstream bytes or patch anchors differ."""
import hashlib
import io
import shutil
import tarfile
import tempfile
import urllib.request
from pathlib import Path, PurePosixPath

VERSION = '9.1.0'
SHA256 = '4e35a06e481e854f69141928d067406397b3ad7a47bfdc095bc31325f44f5d13'
URL = f'https://static.crates.io/crates/librqbit/librqbit-{VERSION}.crate'
ARCHIVE_LIMIT = 8 * 1024 * 1024
EXPANDED_LIMIT = 32 * 1024 * 1024
PATCH_REV = 'kinolite-magnet-bounds-v2'
PATCHES = {
    'src/session.rs': [
        ("fn torrent_from_bytes(bytes: Bytes) -> anyhow::Result<ParsedTorrentFile> {",
         "// KinoLite: constrain untrusted geometry before Lengths::from_torrent and allocation.\nfn kinolite_check_geometry<T: AsRef<[u8]>>(info: &librqbit_core::torrent_metainfo::TorrentMetaV1Info<T>) -> anyhow::Result<()> {\n    let piece = u64::from(info.piece_length);\n    if !(16 * 1024..=4 * 1024 * 1024).contains(&piece) || !piece.is_power_of_two() {\n        bail!(\"unsupported layout\");\n    }\n    let total = match (&info.length, &info.files) {\n        (Some(len), None) => *len,\n        (None, Some(files)) if !files.is_empty() && files.len() <= 128 => {\n            let mut total = 0u64;\n            for file in files {\n                total = total.checked_add(file.length).context(\"unsupported layout\")?;\n            }\n            total\n        }\n        _ => bail!(\"unsupported layout\"),\n    };\n    if total == 0 { bail!(\"unsupported layout\"); }\n    if total > 32 * 1024 * 1024 * 1024u64 { bail!(\"torrent layout exceeds 32 GiB\"); }\n    let count = total.div_ceil(piece);\n    if count > 50_000 || info.pieces.as_ref().len() as u64 != count * 20 {\n        bail!(\"unsupported layout\");\n    }\n    Ok(())\n}\n\nfn torrent_from_bytes(bytes: Bytes) -> anyhow::Result<ParsedTorrentFile> {"),
        ("    let parsed = librqbit_core::torrent_metainfo::torrent_from_bytes(&bytes)?;",
         "    let parsed = librqbit_core::torrent_metainfo::torrent_from_bytes(&bytes)?;\n    kinolite_check_geometry(&parsed.info.data)?;"),
        ("                let info = info.validate()?;",
         "                kinolite_check_geometry(&info)?;\n                let info = info.validate()?;"),
    ],
    'src/peer_info_reader/mod.rs': [
        ('if metadata_size > 32 * 1024 * 1024 {',
         'if metadata_size == 0 || metadata_size > 1024 * 1024 - 16 * 1024 {'),
        ('.as_mut()\n                .unwrap()\n                .record_piece',
         '.as_mut()\n                .ok_or_else(|| anyhow::anyhow!("metadata before handshake"))?\n                .record_piece'),
        ('self.locked.write().replace(inner);',
         'let mut locked = self.locked.write();\n        if locked.is_some() { anyhow::bail!("duplicate metadata handshake"); }\n        locked.replace(inner);\n        drop(locked);'),
    ],
    'src/dht_utils.rs': [
        ('let semaphore = tokio::sync::Semaphore::new(128);',
         'let semaphore = tokio::sync::Semaphore::new(4);'),
        ('for a in initial_addrs {\n        seen.insert(a);\n        unordered.push(read_info_guarded(a));\n    }',
         'for a in initial_addrs.into_iter().take(64) {\n        if seen.insert(a) { unordered.push(read_info_guarded(a)); }\n    }'),
        ('next_addr = addrs.next(), if !addrs_completed => {',
         'next_addr = addrs.next(), if !addrs_completed && unordered.len() < 4 => {'),
        ('if seen.insert(addr) {\n                            unordered.push(read_info_guarded(addr));\n                        }',
         'if seen.insert(addr) {\n                            unordered.push(read_info_guarded(addr));\n                        }\n                        if seen.len() >= 64 { addrs_completed = true; }'),
        ('let mut addrs_completed = false;', 'let mut addrs_completed = seen.len() >= 64;'),
    ],
}


def patch(source, pairs):
    for old, new in pairs:
        if source.count(old) != 1:
            raise ValueError('unexpected pinned source; patch aborted')
        source = source.replace(old, new, 1)
    return source


def extract(data, dest):
    if len(data) > ARCHIVE_LIMIT or hashlib.sha256(data).hexdigest() != SHA256:
        raise ValueError('crate checksum or size mismatch')
    total = 0
    seen = set()
    prefix = f'librqbit-{VERSION}'
    with tarfile.open(fileobj=io.BytesIO(data), mode='r:gz') as archive:
        for member in archive:
            parts = PurePosixPath(member.name).parts
            if not parts or parts[0] != prefix or '..' in parts or '\\' in member.name:
                raise ValueError('unsafe crate path')
            if member.name in seen or len(seen) >= 5000:
                raise ValueError('duplicate or excessive archive entries')
            seen.add(member.name)
            target = dest.joinpath(*parts[1:])
            if member.isdir():
                target.mkdir(parents=True, exist_ok=True)
                continue
            if not member.isfile() or not parts[1:]:
                raise ValueError('unsupported crate entry')
            total += member.size
            if total > EXPANDED_LIMIT:
                raise ValueError('crate expanded size exceeded')
            target.parent.mkdir(parents=True, exist_ok=True)
            with archive.extractfile(member) as src, target.open('xb') as out:
                shutil.copyfileobj(src, out)
    for path, pairs in PATCHES.items():
        target = dest / path
        target.write_text(patch(target.read_text(encoding='utf-8'), pairs), encoding='utf-8')
    if not (dest / 'Cargo.toml').is_file():
        raise ValueError('missing crate manifest')


def main():
    root = Path(__file__).resolve().parents[1] / 'core' / 'vendor'
    root.mkdir(parents=True, exist_ok=True)
    target = root / 'librqbit'
    with urllib.request.urlopen(URL, timeout=30) as response:
        data = response.read(ARCHIVE_LIMIT + 1)
    with tempfile.TemporaryDirectory(prefix='rqbit-', dir=root) as tmp:
        prepared = Path(tmp) / 'source'
        prepared.mkdir()
        extract(data, prepared)
        (prepared / '.kinolite-patch').write_text(PATCH_REV + '\n' + SHA256 + '\n')
        if target.is_symlink() or (target.exists() and not target.is_dir()):
            raise ValueError('unsafe vendor target')
        if target.exists():
            shutil.rmtree(target)
        prepared.rename(target)
    print(f'Prepared librqbit {VERSION}: {PATCH_REV}')


if __name__ == '__main__':
    main()
