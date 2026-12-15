"""Guard the exact user playlist and logo index against silent changes."""
import hashlib
import pathlib
import re
from urllib.parse import urlsplit

assets = pathlib.Path(__file__).resolve().parents[1] / "app/src/main/assets"
raw = (assets / "KinoLite_RU_123.m3u").read_bytes()
assert hashlib.sha256(raw).hexdigest() == "19232ddad723bf26efb63e73daa4a813b0f90d8317c87a95b8791b6e402d9808"
lines = raw.decode("utf-8").splitlines()
assert lines[0] == "#EXTM3U" and len(lines) == 247
ids, urls, groups = set(), set(), set()
for i in range(1, len(lines), 2):
    row = re.fullmatch(r'#EXTINF:-1 tvg-id="([^"]+)" group-title="([^"]+)",(.+)', lines[i])
    assert row is not None
    ids.add(row[1]); groups.add(row[2]); urls.add(lines[i + 1])
    uri = urlsplit(lines[i + 1])
    assert uri.scheme == "https" and uri.hostname and uri.username is None and not uri.fragment
assert len(ids) == len(urls) == 123 and len(groups) == 10
extra = (assets / "KinoLite_RU_entertainment.m3u").read_text(encoding="utf-8").splitlines()
assert len(extra) == 38
for i in range(0, len(extra), 2):
    row = re.fullmatch(r'#EXTINF:-1 tvg-id="([^"]+)" group-title="([^"]+)",(.+)', extra[i])
    assert row is not None and row[1] not in ids and extra[i + 1] not in urls
    uri = urlsplit(extra[i + 1])
    assert uri.scheme == "https" and uri.hostname and uri.username is None and not uri.fragment
    ids.add(row[1]); groups.add(row[2]); urls.add(extra[i + 1])
assert len(ids) == len(urls) == 142 and len(groups) == 10
logos = {}
for row in (assets / "channel-logos.tsv").read_text(encoding="utf-8").splitlines():
    key, url = row.split("\t", 1)
    assert key in ids and key not in logos
    uri = urlsplit(url)
    assert uri.scheme == "https" and uri.hostname and uri.username is None
    logos[key] = url
assert len(logos) == 128
print("Bundled sources: 142 unique channels, 10 groups, 128 mapped logos; PASS (format only)")
