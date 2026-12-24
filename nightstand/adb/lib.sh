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

# Finds adb: already installed, from Android Studio, or fetched from Google into this folder.
need_adb() {
  local tools=$HERE/platform-tools
  PATH=$PATH:$HOME/Library/Android/sdk/platform-tools:$tools
  command -v adb >/dev/null && return
  [ "$(uname)" = Darwin ] || die "adb isn't installed. Get it from https://developer.android.com/tools/releases/platform-tools"
  say "Getting adb from Google. It stays in this folder."
  curl -fsSL -o "$HERE/platform-tools.zip" https://dl.google.com/android/repository/platform-tools-latest-darwin.zip &&
    unzip -qo "$HERE/platform-tools.zip" -d "$HERE" || die "Couldn't get adb. Check the internet connection and try again."
  rm -f "$HERE/platform-tools.zip"
  command -v adb >/dev/null || die "adb didn't unpack properly. Delete $tools and try again."
}

# The names of the devices in one state. A name can hold a space, so split on the tab.
in_state() { adb devices | tr -d '\r' | awk -F'\t' -v s="$1" 'NR > 1 && $2 == s { print $1 }'; }
ask_device() { adb -s "$1" shell getprop "$2" </dev/null 2>/dev/null | tr -d '\r'; }

# Pairs over Wi-Fi, for a tablet that has only wireless debugging on.
pair_tablet() {
  local where code tries=0
  cat <<'HOW'
No tablet on the cable, so let's use Wi-Fi. The tablet and this computer must be on the same network.
On the tablet: Settings > Developer options > Wireless debugging > Pair device with pairing code.
Leave that box open while you type what it shows.
HOW
  read -r -p "  IP address and port: " where
  read -r -p "  Wi-Fi pairing code: " code
  adb pair "$where" "$code" </dev/null 2>&1 | grep -q '^Successfully paired' ||
    die "That didn't pair. The code changes each time the box opens, so run this again with the new one."
  # adb normally finds a paired tablet by itself within a few seconds.
  while [ -z "$(in_state device)" ] && [ "$tries" -lt 8 ]; do sleep 1; tries=$((tries + 1)); done
  [ -z "$(in_state device)" ] || return 0
  say "Paired. Now close that box and look at the Wireless debugging page behind it."
  read -r -p "  IP address and port on that page: " where
  adb connect "$where" </dev/null >/dev/null 2>&1 || true
}

# Points every later adb call at the tablet. It is listed twice when it is on both the cable and Wi-Fi.
pick_tablet() {
  local ready=$1 name id first_id='' pick=''
  if [ "$(printf '%s\n' "$ready" | grep -c .)" = 1 ]; then
    pick=$ready
  else
    while IFS= read -r name; do
      case $(ask_device "$name" ro.product.model) in SM-T86*) ;; *) continue ;; esac
      id=$(ask_device "$name" ro.serialno)
      [ -z "$first_id" ] || [ "$id" = "$first_id" ] ||
        die "More than one Tab S6 is connected. Unplug the others and try again."
      first_id=$id
      # The cable is listed under the serial number itself, and is the faster of the two.
      if [ -z "$pick" ] || [ "$name" = "$id" ]; then pick=$name; fi
    done <<<"$ready"
    [ -n "$pick" ] || die "Several devices are connected and none is a Tab S6. Nothing was changed."
  fi
  export ANDROID_SERIAL=$pick
}

need_tablet() {
  need_adb
  # Started on its own, so that its greeting can't be mistaken for a tablet.
  adb start-server >/dev/null 2>&1 || true
  local ready
  ready=$(in_state device)
  if [ -z "$ready" ]; then
    [ -z "$(in_state unauthorized)" ] ||
      die "The tablet is asking \"Allow USB debugging?\". Tap Allow, then run this again."
    [ -z "$(in_state offline)" ] ||
      die "The tablet is connected but not ready. Unplug it, plug it back in and try again."
    [ -t 0 ] || die "No tablet found. Check the cable, and that USB debugging is on."
    pair_tablet
    ready=$(in_state device)
    [ -n "$ready" ] || die "Still no tablet. Turn on USB debugging too, plug it in and run this again."
  fi
  pick_tablet "$ready"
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
