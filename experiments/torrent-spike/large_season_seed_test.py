#!/usr/bin/env python3
"""Exercise a large logical torrent without materializing its unselected files."""
import hashlib
import socketserver
import struct
import subprocess
import sys
import tempfile
import threading
import time
from pathlib import Path
from make_fixture import bencode
from local_seed_test import PROTOCOL, PEER_ID, exact, frame, Server

PIECE = 1024 * 1024
PREFIX = 3 * 1024 * 1024 * 1024 + 123
SUFFIX = 23


def encode(value):
    if isinstance(value, list):
        return b'l' + b''.join(encode(v) for v in value) + b'e'
    if isinstance(value, dict):
        return b'd' + b''.join(encode(k) + encode(value[k]) for k in sorted(value)) + b'e'
    return bencode(value)


def layout(payload):
    first = PREFIX // PIECE
    selected_bytes = bytes(PREFIX % PIECE) + payload + bytes(SUFFIX)
    selected_hashes = b''.join(hashlib.sha1(selected_bytes[i:i+PIECE]).digest()
                               for i in range(0, len(selected_bytes), PIECE))
    hashes = hashlib.sha1(bytes(PIECE)).digest() * first + selected_hashes
    info = {b'name': b'large-season', b'piece length': PIECE, b'pieces': hashes, b'private': 1,
            b'files': [{b'length': PREFIX, b'path': [b'unused.bin']},
                       {b'length': len(payload), b'path': [b'kinolite-fixture.mp4']},
                       {b'length': SUFFIX, b'path': [b'tail.bin']}]}
    info_raw = encode(info)
    descriptor = encode({b'announce': b'http://127.0.0.1:18080/announce', b'info': info})
    return descriptor, hashlib.sha1(info_raw).digest(), first, selected_bytes


class SeasonSeed(socketserver.BaseRequestHandler):
    def handle(self):
        conn = self.request
        conn.settimeout(45)
        first, data, digest = self.server.first, self.server.data, self.server.digest
        count = first + (len(data) + PIECE - 1) // PIECE
        try:
            handshake = exact(conn, 68)
            if handshake[:20] != PROTOCOL or handshake[28:48] != digest:
                return
            conn.sendall(PROTOCOL + bytes(8) + digest + PEER_ID)
            self.server.connected.set()
            bitfield = bytearray((count + 7) // 8)
            for i in range(first, count):
                bitfield[i // 8] |= 128 >> (i % 8)
            conn.sendall(frame(b'\x05' + bitfield) + frame(b'\x01'))
            while True:
                size = struct.unpack('!I', exact(conn, 4))[0]
                if not size:
                    continue
                if size > 65536:
                    return
                msg = exact(conn, size)
                if msg[0] != 6 or size != 13:
                    continue
                index, begin, length = struct.unpack('!III', msg[1:])
                if index < first or index >= count:
                    self.server.outside_requested.set()
                    return
                offset = (index - first) * PIECE + begin
                if not 0 < length <= 16384 or begin + length > PIECE or offset + length > len(data):
                    return
                time.sleep(0.06)
                conn.sendall(frame(b'\x07' + struct.pack('!II', index, begin) + data[offset:offset+length]))
        except (EOFError, OSError):
            return


def main():
    if len(sys.argv) != 2:
        raise SystemExit('usage: large_season_seed_test.py /path/to/compiled/actor')
    binary = Path(sys.argv[1]).resolve(strict=True)
    with tempfile.TemporaryDirectory(prefix='kinolite-season-') as tmp:
        fixture = Path(tmp) / 'fixture'
        subprocess.run([sys.executable, str(Path(__file__).with_name('make_fixture.py')), str(fixture)], check=True)
        video = fixture / 'kinolite-fixture.mp4'
        payload = video.read_bytes()
        descriptor, digest, first, data = layout(payload)
        torrent = fixture / 'large-season.torrent'
        torrent.write_bytes(descriptor)
        with Server(('127.0.0.1', 0), SeasonSeed) as server:
            server.first, server.data, server.digest = first, data, digest
            server.connected, server.outside_requested = threading.Event(), threading.Event()
            thread = threading.Thread(target=server.serve_forever, daemon=True)
            thread.start()
            try:
                result = subprocess.run([str(binary), '--authorized', str(torrent), '1',
                                         f'127.0.0.1:{server.server_address[1]}', str(video)],
                                        check=True, timeout=150, text=True, stdout=subprocess.PIPE)
                print(result.stdout)
                for marker in ('FIXTURE_BYTES_PASS', 'COMPACT_CACHE_BOUND_PASS', 'ACTOR_STOP_CLEANUP_PASS'):
                    if marker not in result.stdout:
                        raise RuntimeError('missing ' + marker)
                if not server.connected.is_set() or server.outside_requested.is_set():
                    raise RuntimeError('unexpected selected-piece request')
            finally:
                server.shutdown()
                thread.join(timeout=3)


if __name__ == '__main__':
    main()
