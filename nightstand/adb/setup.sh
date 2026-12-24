#!/usr/bin/env bash
# Turns a Galaxy Tab S6 into a nightstand display. restore.sh undoes all of it.
set -euo pipefail
. "$(dirname "${BASH_SOURCE[0]}")/lib.sh"

usage() {
  cat <<'USAGE'
Usage: ./setup.sh [options]
  --apk FILE        the launcher to install (default: nightstand.apk beside this script)
  --quiet-extras    also turn off the apps listed in optional-apps.txt
  --no-lock-screen  also remove the swipe lock, so it always opens on the clock
                    (skipped if the tablet has a PIN, pattern or password)
USAGE
}

APK=$HERE/nightstand.apk
EXTRAS=no
NO_LOCK=no
while [ $# -gt 0 ]; do
  case $1 in
    --apk) [ $# -ge 2 ] || die "--apk needs a file"; APK=$2; shift ;;
    --quiet-extras) EXTRAS=yes ;;
    --no-lock-screen) NO_LOCK=yes ;;
    -h|--help) usage; exit 0 ;;
    *) usage >&2; die "Unknown option: $1" ;;
  esac
  shift
done
[ -f "$APK" ] || die "Can't find $APK"

need_tablet
case $MODEL in
  SM-T86*) ;;
  *) die "This is written for the Tab S6 (SM-T86x), and that is a $MODEL. Nothing was changed." ;;
esac

SETTINGS="secure screensaver_enabled
secure screensaver_components
secure screensaver_activate_on_sleep
secure screensaver_activate_on_dock
system screen_off_timeout
global window_animation_scale
global transition_animation_scale
global animator_duration_scale
global protect_battery
system adaptive_fast_charging"

# Only the first run knows the original values, so a second one must not overwrite them.
BACKUP=$HERE/backup
if [ -f "$BACKUP/settings.txt" ]; then
  say "Keeping the backup from the first run."
else
  mkdir -p "$BACKUP"
  while read -r space key; do
    printf '%s %s %s\n' "$space" "$key" "$(get "$space" "$key")"
  done <<<"$SETTINGS" >"$BACKUP/settings.tmp"
  current_home >"$BACKUP/home.txt"
  mv "$BACKUP/settings.tmp" "$BACKUP/settings.txt"
  say "Saved the current settings in $BACKUP"
fi

say; say "Launcher"
adb install -r "$APK" </dev/null >/dev/null || die "The launcher didn't install. Its message is above."
ok "installed"
sh_ cmd notification allow_listener "$LISTENER" >/dev/null || true
if says "$LISTENER" settings get secure enabled_notification_listeners; then
  ok "can see what is playing"
else
  skip "music access. On the tablet: Nightstand > Settings > Music"
fi
if says 'Added' cmd deviceidle whitelist "+$PKG" || says "$PKG" cmd deviceidle whitelist; then
  ok "allowed to keep running"
else
  skip "battery saving may pause it"
fi
sh_ cmd package set-home-activity "$HOME_ACTIVITY" >/dev/null || true
case $(current_home) in
  "$PKG"/*) ok "is now the home screen" ;;
  *) skip "Android kept the old home screen. On the tablet: Nightstand > Settings > Use Nightstand" ;;
esac

say; say "Screen"
put secure screensaver_components "$DREAM" && put secure screensaver_enabled 1 &&
  put secure screensaver_activate_on_sleep 1 && put secure screensaver_activate_on_dock 1 &&
  ok "the clock returns when another app is left open"
put system screen_off_timeout 120000 && ok "other apps time out after 2 minutes"
put global window_animation_scale 0.5 && put global transition_animation_scale 0.5 &&
  put global animator_duration_scale 0.5 && ok "animations run twice as fast"

say; say "Battery"
if put global protect_battery 1; then
  ok "asked for the 85% limit"
else
  skip "this One UI didn't take the 85% limit"
fi
if put system adaptive_fast_charging 0; then ok "fast charging off, which runs cooler"; else skip "couldn't turn fast charging off"; fi

if [ "$NO_LOCK" = yes ]; then
  say; say "Lock screen"
  if says '^true$' locksettings get-disabled; then
    skip "already off"
  elif says 'set to true' locksettings set-disabled true; then
    touch "$BACKUP/lock-was-on"
    ok "off"
  else
    skip "couldn't turn it off. If the tablet has a PIN, that is why"
  fi
fi

if [ "$EXTRAS" = yes ]; then
  say; say "Extra apps"
  enabled=$(sh_ pm list packages -e)
  while read -r app; do
    case $app in ''|'#'*) continue ;; esac
    grep -qx "package:$app" <<<"$enabled" || continue
    if says 'disabled-user' pm disable-user --user 0 "$app"; then
      echo "$app" >>"$BACKUP/disabled.txt"
      ok "$app"
    else
      skip "$app"
    fi
  done <"$HERE/optional-apps.txt"
fi

sh_ am start -n "$HOME_ACTIVITY" >/dev/null || true
cat <<'DONE'

Done. Two things to check on the tablet:
  1. Settings > Battery and device care > Battery > More battery settings > Protect battery is on.
     Leave it charging: it should stop at 85%. Only that proves the limit works on your tablet.
  2. In Nightstand, open Settings and pick your city.
DONE
