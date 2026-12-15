import hashlib
import socket
import struct
import threading
import unittest
from large_season_seed_test import PREFIX, PIECE, SUFFIX, SeasonSeed, layout
from local_seed_test import PROTOCOL, PEER_ID, Server, exact, frame


class SeasonFixtureTest(unittest.TestCase):
    def test_layout(self):
        payload = b'video' * 300000
        descriptor, digest, first, data = layout(payload)
        self.assertLess(len(descriptor), 1024 * 1024)
        self.assertEqual(first, 3072)
        self.assertEqual(data, bytes(PREFIX % PIECE) + payload + bytes(SUFFIX))
        self.assertIn(hashlib.sha1(data[:PIECE]).digest(), descriptor)
        self.assertEqual(hashlib.sha1(descriptor[descriptor.index(b'4:info')+6:-1]).digest(), digest)

    def test_seed_boundaries(self):
        _, digest, first, data = layout(b'video' * 10000)
        with Server(('127.0.0.1', 0), SeasonSeed) as server:
            server.first, server.data, server.digest = first, data, digest
            server.connected, server.outside_requested = threading.Event(), threading.Event()
            worker = threading.Thread(target=server.serve_forever, daemon=True)
            worker.start()
            try:
                with socket.create_connection(server.server_address, timeout=3) as sock:
                    sock.sendall(PROTOCOL + bytes(8) + digest + PEER_ID)
                    self.assertEqual(exact(sock, 68)[28:48], digest)
                    def message():
                        return exact(sock, struct.unpack('!I', exact(sock, 4))[0])
                    bitfield = message()[1:]
                    self.assertEqual(bitfield[first//8] & (128 >> (first%8)), 128 >> (first%8))
                    self.assertEqual(bitfield[(first-1)//8] & (128 >> ((first-1)%8)), 0)
                    message()
                    sock.sendall(frame(b'\x06'+struct.pack('!III', first, 123, 1024)))
                    self.assertEqual(message()[9:], data[123:123+1024])
                    sock.sendall(frame(b'\x06'+struct.pack('!III', first-1, 0, 1024)))
                    self.assertTrue(server.outside_requested.wait(2))
            finally:
                server.shutdown()
                worker.join(timeout=3)


if __name__ == '__main__':
    unittest.main()
