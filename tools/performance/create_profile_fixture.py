#!/usr/bin/env python3
"""Build an entirely synthetic canonical database for a disposable emulator."""
import gzip
import json
import pathlib
import sqlite3
import struct
import sys
import zlib

out = pathlib.Path(sys.argv[1]).resolve()
out.mkdir(parents=True, exist_ok=True)
contract_path = pathlib.Path("android/app/src/main/assets/native-sqlite-contract-v29.json.gz")
with gzip.open(contract_path, "rt", encoding="utf-8") as source:
    contract = json.load(source)
root = "/data/user/0/com.reianix.app/files/data/profile-fixture"
db_path = out / "library.sqlite3"
if db_path.exists():
    raise SystemExit("Fixture directory must be new")
db = sqlite3.connect(db_path)
db.execute("PRAGMA foreign_keys=ON")
for table in contract["tables"]:
    db.execute(contract["table_sql"][table])
for index in contract["indexes"]:
    if index["origin"] == "c":
        db.execute(index["sql"])
for trigger in contract.get("triggers", []):
    db.execute(trigger["sql"])
db.execute("PRAGMA user_version=" + str(int(contract["sqlite_user_version"])))
db.execute("INSERT INTO schema_migrations(version, applied_at) VALUES (?, ?)", (contract["schema_version"], 1700000000))
def chunk(kind, data):
    return struct.pack(">I", len(data)) + kind + data + struct.pack(">I", zlib.crc32(kind + data) & 0xffffffff)
for anime in range(1, 121):
    title = f"Anime de teste {anime:03d}"
    poster = f"poster-{anime}.png"
    color = bytes(((anime * 37) % 256, (anime * 19) % 256, (anime * 71) % 256))
    pixels = (b"\x00" + color * 240) * 360
    (out / poster).write_bytes(b"\x89PNG\r\n\x1a\n" +
        chunk(b"IHDR", struct.pack(">IIBBBBB", 240, 360, 8, 2, 0, 0, 0)) +
        chunk(b"IDAT", zlib.compress(pixels)) + chunk(b"IEND", b""))
    db.execute("""INSERT INTO anime(id, lookup_title, title, added_at, favorite, media_kind, cover_cache, metadata_status)
        VALUES (?, ?, ?, ?, ?, 'series', ?, 'manual')""",
        (anime, title.lower(), title, 1700000000 + anime, anime % 9 == 0, f"{root}/{poster}"))
    for ep in range(1, 5):
        episode_id = anime * 10 + ep
        file_name = f"{title} - {ep:02d}.mp4"
        db.execute("""INSERT INTO episodes(id, anime_id, path, file_name, season, number, duration, progress, watched)
            VALUES (?, ?, ?, ?, 1, ?, 2.0, ?, ?)""",
            (episode_id, anime, f"{root}/media-{episode_id}.mp4", file_name, ep, 0.5 if ep == 2 and anime % 7 == 0 else 0, ep == 1))
db.commit()
assert db.execute("PRAGMA quick_check").fetchone() == ("ok",)
assert not db.execute("PRAGMA foreign_key_check").fetchall()
db.close()
(out / "reianix_native_storage_onboarding.xml").write_text(
    '<?xml version="1.0" encoding="utf-8" standalone="yes" ?><map>'
    '<boolean name="welcome_initialized_v2" value="true" />'
    '<boolean name="welcome_completed_v2" value="true" />'
    '<boolean name="dismissed" value="true" /></map>', encoding="utf-8")
