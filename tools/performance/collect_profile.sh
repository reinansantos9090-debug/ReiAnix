#!/usr/bin/env bash
set -euo pipefail
# Only for a fresh disposable GitHub-hosted emulator, never a user's phone.
[[ "$(adb shell getprop ro.kernel.qemu | tr -d '\r')" == "1" ]] || { echo "Emulator required"; exit 1; }
[[ "$(adb shell pm list packages com.reianix.app | tr -d '\r')" == "" ]] || { echo "Use a fresh emulator"; exit 1; }
adb root
adb wait-for-device
test "$(adb shell id -u | tr -d '\r')" = "0"
app_apk="$(find android/app/build/outputs/apk/benchmark -name '*.apk' -print -quit)"
test_apk="$(find android/macrobenchmark/build/outputs/apk/benchmark -name '*.apk' -print -quit)"
test -n "$app_apk" && test -n "$test_apk"
adb install "$app_apk"
adb install -t "$test_apk"
adb shell am force-stop com.reianix.app
adb shell cmd locale set-app-locales com.reianix.app --user 0 --locales pt-BR
fixture="$(mktemp -d)"
trap 'rm -rf "$fixture"' EXIT
python3 - "$fixture" <<'FIXTURE_PY'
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
FIXTURE_PY
ffmpeg -hide_banner -loglevel error -f lavfi -i color=c=blue:s=160x90:r=12 -t 2 -c:v libx264 -pix_fmt yuv420p "$fixture/sample.mp4"
adb push "$fixture/." /data/local/tmp/reianix-profile-fixture/
adb shell 'set -e
  app=/data/user/0/com.reianix.app
  owner=$(stat -c "%u:%g" "$app")
  mkdir -p "$app/files/data/profile-fixture" "$app/shared_prefs"
  cp /data/local/tmp/reianix-profile-fixture/library.sqlite3 "$app/files/data/"
  cp /data/local/tmp/reianix-profile-fixture/poster-*.png "$app/files/data/profile-fixture/"
  cp /data/local/tmp/reianix-profile-fixture/reianix_native_storage_onboarding.xml "$app/shared_prefs/"
  for anime in $(seq 1 120); do
    for ep in $(seq 1 4); do
      cp /data/local/tmp/reianix-profile-fixture/sample.mp4 "$app/files/data/profile-fixture/media-$((anime * 10 + ep)).mp4"
    done
  done
  chown -R "$owner" "$app/files" "$app/shared_prefs"
  chmod -R u+rwX,go-rwx "$app/files" "$app/shared_prefs"
  restorecon -RF "$app/files" "$app/shared_prefs"
  rm -rf /data/local/tmp/reianix-profile-fixture'
runner="$(adb shell pm list instrumentation | tr -d '\r' | awk '/com.reianix.macrobenchmark/ {sub(/^instrumentation:/,"",$1); print $1; exit}')"
test -n "$runner"
test_pkg="$(echo "$runner" | cut -d/ -f1)"
adb shell mkdir -p "/sdcard/Android/media/$test_pkg/reianix-profile"
mkdir -p profile-output/raw
adb shell am instrument -w -r \
  -e class com.reianix.macrobenchmark.ReiAnixProfileGenerator \
  -e androidx.benchmark.enabledRules BaselineProfile \
  -e additionalTestOutputDir "/sdcard/Android/media/$test_pkg/reianix-profile" \
  "$runner" | tee profile-output/instrumentation.log
grep -Eq 'OK \(2 tests?\)' profile-output/instrumentation.log
adb pull "/sdcard/Android/media/$test_pkg/reianix-profile/." profile-output/raw/
python3 - <<'PY'
from pathlib import Path
root = Path("profile-output")
def combine(kind):
    files = sorted((root / "raw").rglob(f"*{kind}-prof*.txt"))
    rules = {line.strip() for f in files for line in f.read_text().splitlines()
             if line.strip() and not line.startswith("#")}
    if rules:
        (root / f"{kind}-prof.txt").write_text("\n".join(sorted(rules)) + "\n")
    return rules
if not any("Lcom/reianix/reianix_local/" in r for r in combine("baseline")):
    raise SystemExit("No ReiAnix baseline rules collected")
combine("startup")
PY
