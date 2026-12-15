#!/usr/bin/env python3
"""Loopback-only BEP 9 fixture for an original generated video."""
import hashlib
import json
import re
import socketserver
import struct
import subprocess
import sys
import tempfile
import threading
import time
from pathlib import Path
from make_fixture import PIECE, bencode
from local_seed_test import PROTOCOL, PEER_ID, exact, frame, Server

META_PIECE = 16 * 1024


def info_bytes(payload):
    pieces = b''.join(hashlib.sha1(payload[i:i+PIECE]).digest()
                      for i in range(0, len(payload), PIECE))
    return bencode({b'name': b'kinolite-fixture.mp4', b'length': len(payload),
                    b'piece length': PIECE, b'pieces': pieces, b'private': 1})


def metadata_reply(info, piece, extension):
    offset = piece * META_PIECE
    if piece < 0 or offset >= len(info) or not 1 <= extension <= 255:
        raise ValueError('invalid metadata request')
    header = bencode({b'msg_type': 1, b'piece': piece, b'total_size': len(info)})
    return frame(bytes([20, extension]) + header + info[offset:offset+META_PIECE])


class MagnetSeed(socketserver.BaseRequestHandler):
    def handle(self):
        conn = self.request
        conn.settimeout(45)
        payload, info, info_hash = self.server.payload, self.server.info, self.server.info_hash
        count = (len(payload) + PIECE - 1) // PIECE
        extension = None
        try:
            handshake = exact(conn, 68)
            if handshake[:20] != PROTOCOL or handshake[28:48] != info_hash:
                return
            if not handshake[25] & 16:
                return
            reserved = bytes([0, 0, 0, 0, 0, 16, 0, 0])
            conn.sendall(PROTOCOL + reserved + info_hash + PEER_ID)
            announced = 32 * 1024 * 1024 if self.server.oversize else len(info)
            conn.sendall(frame(b'\x14\x00' + bencode({b'm': {b'ut_metadata': 1}, b'metadata_size': announced})))
            self.server.handshake_seen.set()
            bitfield = bytearray((count + 7) // 8)
            for i in range(count):
                bitfield[i // 8] |= 128 >> (i % 8)
            conn.sendall(frame(b'\x05' + bitfield) + frame(b'\x01'))
            while True:
                size = struct.unpack('!I', exact(conn, 4))[0]
                if not size:
                    continue
                if size > 65536:
                    return
                msg = exact(conn, size)
                if msg[:2] == b'\x14\x00':
                    match = re.search(rb'11:ut_metadatai([0-9]{1,3})e', msg[2:])
                    if match:
                        extension = int(match.group(1))
                elif msg[:2] == b'\x14\x01':
                    if self.server.oversize:
                        self.server.oversize_requested.set()
                        return
                    match = re.fullmatch(rb'd8:msg_typei0e5:piecei([0-9]{1,6})ee', msg[2:])
                    if match is None or extension is None:
                        return
                    conn.sendall(metadata_reply(info, int(match.group(1)), extension))
                elif msg[0] == 6 and size == 13:
                    index, begin, length = struct.unpack('!III', msg[1:])
                    offset = index * PIECE + begin
                    if index >= count or not 0 < length <= 16384 or begin + length > PIECE or offset + length > len(payload):
                        return
                    time.sleep(0.06)
                    conn.sendall(frame(b'\x07' + struct.pack('!II', index, begin) + payload[offset:offset+length]))
        except (EOFError, OSError, ValueError):
            return


def run_case(binary, video, payload, info, oversize):
    with Server(('127.0.0.1', 0), MagnetSeed) as server:
        server.payload, server.info = payload, info
        server.info_hash = hashlib.sha1(info).digest()
        server.oversize = oversize
        server.oversize_requested = threading.Event()
        server.handshake_seen = threading.Event()
        thread = threading.Thread(target=server.serve_forever, daemon=True)
        thread.start()
        try:
            mode = '--reject-magnet' if oversize else '--authorized-magnet'
            result = subprocess.run([str(binary), mode, server.info_hash.hex(), '0',
                                     f'127.0.0.1:{server.server_address[1]}', str(video)],
                                    check=True, timeout=150, text=True, stdout=subprocess.PIPE)
            print(result.stdout)
            markers = ['MAGNET_REJECTION_CLEANUP_PASS'] if oversize else ['FIXTURE_BYTES_PASS', 'ACTOR_STOP_CLEANUP_PASS']
            if any(marker not in result.stdout for marker in markers):
                raise RuntimeError('missing acceptance marker')
            if not server.handshake_seen.is_set():
                raise RuntimeError('metadata handshake was never exercised')
            if oversize and server.oversize_requested.is_set():
                raise RuntimeError('oversized metadata was requested')
        finally:
            server.shutdown()
            thread.join(timeout=3)


def main():
    if len(sys.argv) != 2:
        raise SystemExit('usage: magnet_seed_test.py /path/to/compiled/actor')
    binary = Path(sys.argv[1]).resolve(strict=True)
    with tempfile.TemporaryDirectory(prefix='kinolite-magnet-') as tmp:
        fixture = Path(tmp) / 'fixture'
        subprocess.run([sys.executable, str(Path(__file__).with_name('make_fixture.py')), str(fixture)], check=True)
        video = fixture / 'kinolite-fixture.mp4'
        payload = video.read_bytes()
        info = info_bytes(payload)
        manifest = json.loads((fixture / 'manifest.json').read_text())
        assert hashlib.sha1(info).hexdigest() == manifest['info_hash']
        run_case(binary, video, payload, info, False)
        run_case(binary, video, payload, info, True)


if __name__ == '__main__':
    main()
