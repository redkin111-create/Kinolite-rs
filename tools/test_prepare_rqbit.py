import hashlib
import io
import tarfile
import tempfile
import unittest
from pathlib import Path
from unittest.mock import patch
import prepare_rqbit as prep


def make_archive(files):
    result = io.BytesIO()
    with tarfile.open(fileobj=result, mode='w:gz') as tar:
        for name, content in files.items():
            entry = tarfile.TarInfo(name)
            entry.size = len(content)
            tar.addfile(entry, io.BytesIO(content))
    return result.getvalue()


class PrepareTest(unittest.TestCase):
    def fixture(self):
        prefix = f'librqbit-{prep.VERSION}/'
        files = {prefix + 'Cargo.toml': b'[package]\nname="librqbit"\n'}
        for name, pairs in prep.PATCHES.items():
            files[prefix + name] = '\n\n'.join(old for old, _ in pairs).encode()
        return files

    def extract(self, files, dest):
        data = make_archive(files)
        with patch.object(prep, 'SHA256', hashlib.sha256(data).hexdigest()):
            prep.extract(data, dest)

    def test_patch_exact_once(self):
        self.assertEqual(prep.patch('a', [('a', 'b')]), 'b')
        for source in ('missing', 'aa'):
            with self.assertRaises(ValueError):
                prep.patch(source, [('a', 'b')])

    def test_all_patch_anchors(self):
        with tempfile.TemporaryDirectory() as tmp:
            dest = Path(tmp)
            self.extract(self.fixture(), dest)
            for name, pairs in prep.PATCHES.items():
                content = (dest / name).read_text()
                for _, new in pairs:
                    self.assertIn(new, content)

    def test_bad_checksum(self):
        with tempfile.TemporaryDirectory() as tmp, self.assertRaises(ValueError):
            prep.extract(b'wrong', Path(tmp))

    def test_path_escape(self):
        files = self.fixture()
        files[f'librqbit-{prep.VERSION}/../escape'] = b'bad'
        with tempfile.TemporaryDirectory() as tmp, self.assertRaises(ValueError):
            self.extract(files, Path(tmp))

    def test_changed_source(self):
        files = self.fixture()
        files[f'librqbit-{prep.VERSION}/src/dht_utils.rs'] = b'changed'
        with tempfile.TemporaryDirectory() as tmp, self.assertRaises(ValueError):
            self.extract(files, Path(tmp))

    def test_expanded_limit(self):
        with tempfile.TemporaryDirectory() as tmp, patch.object(prep, 'EXPANDED_LIMIT', 8), self.assertRaises(ValueError):
            self.extract(self.fixture(), Path(tmp))


if __name__ == '__main__':
    unittest.main()
