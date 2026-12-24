#!/usr/bin/env bash
# Puts back everything that setup.sh changed, and removes the launcher.
set -euo pipefail
. "$(dirname "${BASH_SOURCE[0]}")/lib.sh"

BACKUP=$HERE/backup
[ -f "$BACKUP/settings.txt" ] || die "There is no backup here, so there is nothing to put back."
need_tablet

say; say "Settings"
while read -r space key value; do
  if put_back "$space" "$key" "$value"; then ok "$key"; else skip "$key"; fi
done <"$BACKUP/settings.txt"

if [ -f "$BACKUP/disabled.txt" ]; then
  say; say "Extra apps"
  while read -r app; do
    if says 'enabled' pm enable "$app"; then ok "$app"; else skip "$app"; fi
  done <"$BACKUP/disabled.txt"
fi

if [ -f "$BACKUP/lock-was-on" ]; then
  sh_ locksettings set-disabled false >/dev/null && ok "lock screen back on"
fi

say; say "Home screen"
old_home=$(cat "$BACKUP/home.txt" 2>/dev/null || true)
case $old_home in
  */*) sh_ cmd package set-home-activity "$old_home" >/dev/null && ok "back to $old_home" ;;
  *) skip "Android will ask which home screen to use" ;;
esac
if says '^package:' pm path "$PKG"; then
  adb uninstall "$PKG" </dev/null >/dev/null && ok "launcher removed"
fi

mv "$BACKUP" "$HERE/backup-restored-$(date +%Y%m%d-%H%M%S)"
say; say "Done. The tablet is back as it was."
