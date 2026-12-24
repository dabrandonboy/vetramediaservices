# shellcheck shell=bash disable=SC2034
# Shared by setup.sh and restore.sh.
PKG=com.nightstand.launcher
HOME_ACTIVITY=$PKG/.MainActivity
DREAM=$PKG/.AmbientDream
LISTENER=$PKG/.MediaListener
HERE=$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)

say()  { printf '%s\n' "$*"; }
ok()   { printf '  ok    %s\n' "$*"; }
skip() { printf '  skip  %s\n' "$*"; }
die()  { printf '\n%s\n' "$*" >&2; exit 1; }

# adb reads standard input, which would swallow the rest of a list being looped over.
sh_() { adb shell "$@" </dev/null | tr -d '\r'; }

get()  { sh_ settings get "$1" "$2"; }

# put NAMESPACE KEY VALUE: writes it and reads it back, since One UI ignores keys it doesn't know.
put() {
  sh_ settings put "$1" "$2" "$3" >/dev/null 2>&1 || true
  [ "$(get "$1" "$2")" = "$3" ]
}

# put_back NAMESPACE KEY VALUE: "null" is how Android says a setting was never set.
put_back() {
  if [ "$3" = null ]; then sh_ settings delete "$1" "$2" >/dev/null; else put "$1" "$2" "$3"; fi
}

need_tablet() {
  command -v adb >/dev/null || die "adb isn't installed. On a Mac: brew install --cask android-platform-tools"
  local states
  states=$(adb devices | tr -d '\r' | awk 'NR > 1 && NF >= 2 { print $2 }')
  case $(printf '%s' "$states" | grep -c .) in
    0) die "No tablet found. Check the cable, and that USB debugging is on." ;;
    1) ;;
    *) die "More than one device is connected. Unplug the others, or set ANDROID_SERIAL to the tablet's." ;;
  esac
  case $states in
    device) ;;
    unauthorized) die "The tablet is asking \"Allow USB debugging?\". Tap Allow, then run this again." ;;
    *) die "The tablet is connected but not ready ($states). Unplug it, plug it back in and try again." ;;
  esac
  MODEL=$(sh_ getprop ro.product.model)
  RELEASE=$(sh_ getprop ro.build.version.release)
  say "Found $MODEL on Android $RELEASE."
}

# says PATTERN COMMAND...: runs a command on the tablet and looks for PATTERN in its answer.
says() {
  local pattern=$1 answer
  shift
  answer=$(sh_ "$@" 2>&1) || true
  grep -q "$pattern" <<<"$answer"
}

current_home() {
  sh_ cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME | tail -1
}
