#!/system/bin/sh
# OppoPilot managed developer-options-v1
# SPDX-License-Identifier: GPL-3.0-only
# KernelSU boot script (/data/adb/service.d/): turns Developer options and USB debugging back on
# after a (soft) reboot. ColorOS clears both at every boot, so otherwise you have to tap Build
# number again and re-enable USB debugging by hand each time. This waits for the framework, then
# sets the same two switches: Settings > Developer options (development_settings_enabled) and
# Developer options > USB debugging (adb_enabled). Android's own USB-debugging authorisation still
# applies: a computer connecting over USB must still be allowed on the tablet's prompt.
LOG=/data/adb/oppopilot/developer/developer-options.log
: > "$LOG"
until [ "$(getprop sys.boot_completed)" = 1 ]; do sleep 2; done
# The settings don't always stick on the first try this early in boot, so check and repeat.
for try in 1 2 3 4 5; do
  settings put global development_settings_enabled 1
  settings put global adb_enabled 1
  sleep 3
  if [ "$(settings get global development_settings_enabled)" = 1 ] \
    && [ "$(settings get global adb_enabled)" = 1 ]; then
    echo "$(date '+%F %T') developer options and USB debugging on (try $try)" >> "$LOG"
    exit 0
  fi
done
echo "$(date '+%F %T') the settings would not stay on" >> "$LOG"
