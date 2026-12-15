#!/system/bin/sh
# Ember: system font bind-mount manager for ColorOS 17 (OPD2515).
#
# Mounts the user-chosen font file and Ember's patched font XMLs over /system and /system_ext
# without touching any read-only partition. A cold reboot always returns to stock fonts.
#
# Usage: font.sh apply | restore | status
# FONT_DIR / FONT_MOUNTS / FONT_DRY exist for JVM tests only.
set -eu

D=${FONT_DIR:-/data/adb/oppopilot/fonts}
MOUNTS=${FONT_MOUNTS:-/proc/1/mounts}
LIST=$D/mounts.list
STATUS=$D/status
POST_FS=/data/adb/post-fs-data.d/oppopilot_fonts.sh

# Android apps (including Ember's su shell) run in an isolated per-app mount namespace.
# Re-enter PID 1's global mount namespace so bind mounts are inherited by zygote on soft reboot.
if [ -z "${FONT_DRY:-}" ] && [ -z "${FONT_IN_GLOBAL_NS:-}" ]; then
  self_ns=$(readlink /proc/self/ns/mnt 2>/dev/null || true)
  init_ns=$(readlink /proc/1/ns/mnt 2>/dev/null || true)
  if [ -n "$self_ns" ] && [ -n "$init_ns" ] && [ "$self_ns" != "$init_ns" ]; then
    export FONT_IN_GLOBAL_NS=1
    exec /system/bin/nsenter -t 1 -m -- /system/bin/sh "$0" "$@"
  fi
fi

ALL_TARGETS="
/system/fonts/Roboto-Regular.ttf
/system/fonts/RobotoStatic-Regular.ttf
/system/fonts/SysSans-En-Regular.ttf
/system/fonts/OplusOSUI-XThin.ttf
/system/etc/font_fallback.xml
/system/etc/fonts.xml
/system_ext/etc/fonts_base.xml
/system_ext/etc/fonts_ule.xml
"

set_status() {
  mkdir -p "$D"
  printf '%s\n' "$1" > "$STATUS"
}

is_mounted() {
  grep -q " $1 " "$MOUNTS" 2>/dev/null
}

unmount_all() {
  for t in $ALL_TARGETS; do
    if [ -n "${FONT_DRY:-}" ]; then continue; fi
    n=0
    while is_mounted "$t" && [ "$n" -lt 4 ]; do
      umount "$t" 2>/dev/null || umount -l "$t" 2>/dev/null || break
      n=$((n + 1))
    done
    if is_mounted "$t"; then
      set_status "error: could not unmount $t"
      echo "Could not unmount $t" >&2
      exit 1
    fi
  done
}

install_boot_hook() {
  if [ -n "${FONT_DRY:-}" ] || [ ! -d /data/adb/post-fs-data.d ]; then return 0; fi
  if [ -f "$POST_FS" ] && ! head -n 3 "$POST_FS" | grep -qF '# Ember: system font'; then
    return 0
  fi
  cat > "$POST_FS.new" <<'EOF'
#!/system/bin/sh
# Ember: system font
[ -f /data/adb/oppopilot/fonts/font.sh ] && [ -f /data/adb/oppopilot/fonts/mounts.list ] || exit 0
sh /data/adb/oppopilot/fonts/font.sh apply >/dev/null 2>&1 || true
EOF
  chmod 755 "$POST_FS.new"
  mv -f "$POST_FS.new" "$POST_FS"
}

remove_boot_hook() {
  if [ -n "${FONT_DRY:-}" ]; then return 0; fi
  if [ -f "$POST_FS" ] && head -n 3 "$POST_FS" | grep -qF '# Ember: system font'; then
    rm -f "$POST_FS"
  fi
}

cmd=${1:-status}
case "$cmd" in
  apply)
    [ -d "$D" ] && [ ! -L "$D" ] || { echo "Font directory missing" >&2; exit 1; }
    [ -f "$LIST" ] || { set_status off; exit 0; }
    unmount_all
    count=0
    while IFS='|' read -r src dst; do
      [ -n "$src" ] && [ -n "$dst" ] || continue
      case "$dst" in
        /system/fonts/*|/system/etc/*|/system_ext/etc/*) ;;
        *) set_status "error: disallowed target $dst"; exit 1 ;;
      esac
      case "$src" in
        "$D"/*) ;;
        *) set_status "error: disallowed source $src"; exit 1 ;;
      esac
      [ -f "$src" ] || { set_status "error: missing staged file $src"; exit 1; }
      [ -f "$dst" ] || continue
      chmod 644 "$src"
      if [ -z "${FONT_DRY:-}" ]; then
        chown root:root "$src"
        chcon u:object_r:system_file:s0 "$src"
        mount --bind "$src" "$dst" || { unmount_all; set_status "error: bind mount failed for $dst"; exit 1; }
        cmp -s "$src" "$dst" || { unmount_all; set_status "error: readback mismatch for $dst"; exit 1; }
      fi
      count=$((count + 1))
    done < "$LIST"
    [ "$count" -gt 0 ] || { set_status "error: no mounts applied"; exit 1; }
    install_boot_hook
    set_status "active $count"
    echo "applied $count"
    ;;
  restore)
    unmount_all
    remove_boot_hook
    set_status off
    echo "restored"
    ;;
  status)
    count=0
    for t in $ALL_TARGETS; do
      if is_mounted "$t"; then
        count=$((count + 1))
        echo "mount:$t"
      fi
    done
    echo "count:$count"
    ;;
  *)
    echo "Unknown command: $cmd" >&2
    exit 2
    ;;
esac
