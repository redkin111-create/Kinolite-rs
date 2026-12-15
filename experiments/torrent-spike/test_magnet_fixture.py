import hashlib
import socket
import struct
import threading
import unittest
from magnet_seed_test import MagnetSeed, META_PIECE, info_bytes, metadata_reply
from local_seed_test import PROTOCOL, PEER_ID, Server, exact, frame
from make_fixture import bencode


class MagnetFixtureTest(unittest.TestCase):
    def test_metadata_piece_boundaries(self):
        info = b'x' * (META_PIECE + 3)
        reply = metadata_reply(info, 1, 7)
        self.assertEqual(struct.unpack('!I', reply[:4])[0], len(reply)-4)
        self.assertEqual(reply[4:6], b'\x14\x07')
        self.assertTrue(reply.endswith(b'xxx'))
        for piece, extension in [(-1, 7), (2, 7), (0, 0), (0, 256)]:
            with self.assertRaises(ValueError):
                metadata_reply(info, piece, extension)

    def exchange(self, oversize):
        payload = b'12345678' * 10000
        info = info_bytes(payload)
        with Server(('127.0.0.1', 0), MagnetSeed) as server:
            server.payload, server.info = payload, info
            server.info_hash = hashlib.sha1(info).digest()
            server.oversize = oversize
            server.oversize_requested = threading.Event()
            server.handshake_seen = threading.Event()
            worker = threading.Thread(target=server.serve_forever, daemon=True)
            worker.start()
            try:
                with socket.create_connection(server.server_address, timeout=3) as sock:
                    reserved = bytes([0, 0, 0, 0, 0, 16, 0, 0])
                    sock.sendall(PROTOCOL + reserved + server.info_hash + PEER_ID)
                    self.assertEqual(exact(sock, 68)[28:48], server.info_hash)
                    def message():
                        return exact(sock, struct.unpack('!I', exact(sock, 4))[0])
                    handshake = message()
                    self.assertTrue(server.handshake_seen.wait(2))
                    self.assertIn(b'13:metadata_sizei' + str(32*1024*1024 if oversize else len(info)).encode() + b'e', handshake)
                    message(); message()
                    sock.sendall(frame(b'\x14\x00' + bencode({b'm': {b'ut_metadata': 7}})))
                    sock.sendall(frame(b'\x14\x01' + bencode({b'msg_type': 0, b'piece': 0})))
                    if oversize:
                        self.assertTrue(server.oversize_requested.wait(2))
                    else:
                        self.assertEqual(message(), metadata_reply(info, 0, 7)[4:])
                        sock.sendall(frame(b'\x06'+struct.pack('!III', 0, 0, 1024)))
                        self.assertEqual(message()[9:], payload[:1024])
            finally:
                server.shutdown()
                worker.join(timeout=3)

    def test_valid_fixture(self):
        self.exchange(False)

    def test_oversize_fixture_detects_request(self):
        self.exchange(True)


if __name__ == '__main__':
    unittest.main()
