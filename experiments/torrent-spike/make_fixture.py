#!/usr/bin/env python3
"""Generate our own small test MP4 and BEP-3 descriptor; no internet access."""
import argparse
import hashlib
import json
from pathlib import Path
import subprocess

PIECE = 64 * 1024


def bencode(value):
    if isinstance(value, bytes):
        return str(len(value)).encode() + b':' + value
    if isinstance(value, int):
        return b'i' + str(value).encode() + b'e'
    if isinstance(value, dict):
        return b'd' + b''.join(bencode(k) + bencode(value[k]) for k in sorted(value)) + b'e'
    raise TypeError(type(value))


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('output', type=Path, help='new output directory')
    args = parser.parse_args()
    args.output.mkdir(parents=True, exist_ok=False)
    video = args.output / 'kinolite-fixture.mp4'
    subprocess.run(['ffmpeg', '-v', 'error', '-nostdin', '-f', 'lavfi', '-i',
                    'testsrc2=size=640x360:rate=25', '-f', 'lavfi', '-i',
                    'sine=frequency=440:sample_rate=48000', '-t', '30',
                    '-c:v', 'libx264', '-threads', '1', '-pix_fmt', 'yuv420p',
                    '-c:a', 'aac', '-movflags', '+faststart', str(video)], check=True)
    payload = video.read_bytes()
    assert 2 * PIECE < len(payload) < 256 * 1024 * 1024
    pieces = b''.join(hashlib.sha1(payload[i:i+PIECE]).digest()
                      for i in range(0, len(payload), PIECE))
    info = {b'name': video.name.encode(), b'length': len(payload),
            b'piece length': PIECE, b'pieces': pieces, b'private': 1}
    # Deliberately local-only. A seeder must be supplied separately for the network test.
    torrent = args.output / 'kinolite-fixture.torrent'
    torrent.write_bytes(bencode({b'announce': b'http://127.0.0.1:18080/announce', b'info': info}))
    manifest = {'license': 'CC0-1.0; generated test pattern and tone',
                'video_bytes': len(payload), 'piece_count': len(pieces)//20,
                'info_hash': hashlib.sha1(bencode(info)).hexdigest(),
                'video_sha256': hashlib.sha256(payload).hexdigest(),
                'torrent_sha256': hashlib.sha256(torrent.read_bytes()).hexdigest()}
    (args.output / 'manifest.json').write_text(json.dumps(manifest, indent=2)+'\n')
    print(json.dumps(manifest))


if __name__ == '__main__':
    main()
