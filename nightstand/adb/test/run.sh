#!/usr/bin/env bash
# Runs setup and restore against a pretend tablet, and checks that restore leaves no trace.
set -euo pipefail
here=$(cd "$(dirname "$0")" && pwd)
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
mkdir "$work/bin"
cp "$here/fake-adb" "$work/bin/adb"
export PATH="$work/bin:$PATH" FAKE_TABLET=$work/tablet.json
fails=0
check() { if eval "$2"; then echo "pass  $1"; else echo "FAIL  $1"; fails=$((fails + 1)); fi; }

fresh() {
  rm -rf "$work/adb"
  mkdir "$work/adb"
  cp "$here"/../*.sh "$here"/../*.txt "$work/adb/"
  touch "$work/adb/nightstand.apk"
  cat >"$FAKE_TABLET" <<'JSON'
{"devices": [["R52", "device"]], "model": "SM-T860", "code": "123456", "finds_itself": true, "ignored": [], "home": "com.sec.android.app.launcher/.activities.LauncherActivity",
 "lock_off": false, "pin": false,
 "settings": {"system screen_off_timeout": "30000", "global window_animation_scale": "1.0", "system adaptive_fast_charging": "1",
              "secure screensaver_components": "com.old/.Dream"},
 "apps": {"com.facebook.system": "enabled", "com.samsung.android.arzone": "disabled", "com.android.chrome": "enabled"}}
JSON
}
state() { python3 -c "import json,os; s=json.load(open(os.environ['FAKE_TABLET'])); s['settings'].pop('secure enabled_notification_listeners',None); print(json.dumps(s,sort_keys=True))"; }
set_state() { python3 -c "import json,os,sys; p=os.environ['FAKE_TABLET']; s=json.load(open(p)); s.update(json.loads(sys.argv[1])); json.dump(s,open(p,'w'))" "$1"; }

fresh
before=$(state)
"$work/adb/setup.sh" --quiet-extras --no-lock-screen >"$work/out"
check "becomes the home screen" 'grep -q "is now the home screen" "$work/out"'
check "sets the 85% limit" 'state | grep -q "\"global protect_battery\": \"1\""'
check "turns off an extra app" 'state | grep -q "\"com.facebook.system\": \"disabled\""'
check "leaves other apps alone" 'state | grep -q "\"com.android.chrome\": \"enabled\""'
"$work/adb/setup.sh" --quiet-extras --no-lock-screen >"$work/out"
check "a second run keeps the first backup" 'grep -q "screen_off_timeout 30000" "$work/adb/backup/settings.txt"'
"$work/adb/restore.sh" >"$work/out"
check "restore puts everything back" '[ "$(state)" = "$before" ]'
check "restore won't run twice" '! "$work/adb/restore.sh" >/dev/null 2>&1'

fresh
set_state '{"ignored": ["protect_battery"], "pin": true}'
"$work/adb/setup.sh" --no-lock-screen >"$work/out"
check "says when the limit isn't taken" 'grep -q "skip.*85%" "$work/out"'
check "keeps a PIN" 'grep -q "skip.*PIN" "$work/out"'

WIFI='["adb-R52-x._adb-tls-connect._tcp", "device", "R52", "SM-T860"]'
for case in "[$WIFI, [\"R52\", \"device\"]]" "[$WIFI]" "[[\"R52\", \"unauthorized\"], $WIFI]" \
  '[["R3C", "device", "R3C", "SM-S911U"], ["R52", "device"]]'; do
  fresh
  set_state "{\"devices\": $case}"
  "$work/adb/setup.sh" >"$work/out" 2>&1 || true
  check "finds the tablet in $case" 'grep -q "is now the home screen" "$work/out"'
done

# Runs setup in a terminal of its own and types the given lines, since it only asks a person.
typing() {
  python3 - "$work/adb/setup.sh" "$@" >"$work/out" 2>&1 <<'PY'
import os, pty, sys
pid, tty = pty.fork()
if pid == 0:
    os.execv(sys.argv[1], sys.argv[1:2])
os.write(tty, ("\n".join(sys.argv[2:]) + "\n").encode())
try:
    while chunk := os.read(tty, 4096):
        sys.stdout.write(chunk.decode())
except OSError:
    pass
sys.exit(os.waitstatus_to_exitcode(os.waitpid(pid, 0)[1]))
PY
}
fresh
set_state '{"devices": []}'
check "pairs over Wi-Fi" 'typing 192.168.1.5:40001 123456 && grep -q "is now the home screen" "$work/out"'
fresh
set_state '{"devices": [], "finds_itself": false}'
check "connects by address after pairing" 'typing 192.168.1.5:40001 123456 192.168.1.5:40002 && grep -q "is now the home screen" "$work/out"'
fresh
set_state '{"devices": []}'
check "stops at a wrong code" '! typing 192.168.1.5:40001 999999 && grep -q "didn.t pair" "$work/out" && [ ! -e "$work/adb/backup" ]'

for case in '{"devices": []}' '{"devices": [["R52", "unauthorized"]]}' '{"devices": [["R52", "offline"]]}' \
  '{"devices": [["R52", "device"], ["R53", "device"]]}' '{"model": "SM-S911U"}'; do
  fresh
  set_state "$case"
  before=$(state)
  check "changes nothing with $case" '! "$work/adb/setup.sh" >/dev/null 2>&1 </dev/null && [ "$(state)" = "$before" ] && [ ! -e "$work/adb/backup" ]'
done
[ "$fails" = 0 ] || exit 1
