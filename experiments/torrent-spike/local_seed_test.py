#!/usr/bin/env python3
"""Loopback-only test peer for our generated video, not a production tracker."""
import hashlib
import json
import socket
import socketserver
import struct
import subprocess
import sys
import tempfile
import threading
import time
from pathlib import Path
from make_fixture import PIECE

PROTOCOL = b'\x13BitTorrent protocol'
PEER_ID = b'-KL0001-000000000001'


def exact(sock, count):
    data = bytearray()
    while len(data) < count:
        part = sock.recv(count - len(data))
        if not part:
            raise EOFError
        data.extend(part)
    return bytes(data)


def frame(message):
    return struct.pack('!I', len(message)) + message


class Seed(socketserver.BaseRequestHandler):
    def handle(self):
        conn = self.request
        conn.settimeout(45)
        payload, info_hash = self.server.payload, self.server.info_hash
        count = (len(payload) + PIECE - 1) // PIECE
        try:
            handshake = exact(conn, 68)
            if handshake[:20] != PROTOCOL or handshake[28:48] != info_hash:
                return
            conn.sendall(PROTOCOL + bytes(8) + info_hash + PEER_ID)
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
                if msg[0] != 6 or size != 13:
                    continue
                index, begin, length = struct.unpack('!III', msg[1:])
                offset = index * PIECE + begin
                if index >= count or length == 0 or length > 16384 or begin + length > PIECE or offset + length > len(payload):
                    return
                # Slow the seed enough to distinguish read-before-completion.
                time.sleep(0.06)
                conn.sendall(frame(b'\x07' + struct.pack('!II', index, begin) + payload[offset:offset+length]))
        except (EOFError, OSError):
            return


class Server(socketserver.ThreadingTCPServer):
    daemon_threads = True


def main():
    if len(sys.argv) != 2:
        raise SystemExit('usage: local_seed_test.py /path/to/compiled/spike')
    binary = Path(sys.argv[1]).resolve(strict=True)
    with tempfile.TemporaryDirectory(prefix='kinolite-fixture-') as tmp:
        fixture = Path(tmp) / 'fixture'
        subprocess.run([sys.executable, str(Path(__file__).with_name('make_fixture.py')), str(fixture)], check=True)
        video = fixture / 'kinolite-fixture.mp4'
        descriptor = fixture / 'kinolite-fixture.torrent'
        manifest = json.loads((fixture / 'manifest.json').read_text())
        data = video.read_bytes()
        assert hashlib.sha256(data).hexdigest() == manifest['video_sha256']
        with Server(('127.0.0.1', 0), Seed) as server:
            server.payload, server.info_hash = data, bytes.fromhex(manifest['info_hash'])
            thread = threading.Thread(target=server.serve_forever, daemon=True)
            thread.start()
            try:
                result = subprocess.run([str(binary), '--authorized', str(descriptor), '0',
                                         f'127.0.0.1:{server.server_address[1]}', str(video)],
                                        check=True, timeout=150, text=True, stdout=subprocess.PIPE)
                print(result.stdout)
                if 'FIXTURE_BYTES_PASS' not in result.stdout:
                    raise RuntimeError('missing byte verification marker')
            finally:
                server.shutdown()
                thread.join(timeout=3)


if __name__ == '__main__':
    main()
