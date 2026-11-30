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
python3 tools/performance/create_profile_fixture.py "$fixture"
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
