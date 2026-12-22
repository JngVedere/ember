// SPDX-License-Identifier: GPL-3.0-only
package dev.mokomis.oppopilot.core;

import java.io.*;
import java.security.MessageDigest;
import java.util.Base64;

public final class Shell {
  private Shell() {}

  public static String quote(String value) {
    return "'" + value.replace("'", "'\\''") + "'";
  }

  public static String hash(byte[] bytes) throws Exception {
    StringBuilder out = new StringBuilder();
    for (byte b : MessageDigest.getInstance("SHA-256").digest(bytes))
      out.append(String.format("%02x", b & 255));
    return out.toString();
  }

  public static String stage(String path, byte[] bytes) throws Exception {
    return "base64 -d > "
        + quote(path)
        + " <<'OPPOPILOT_BYTES'\n"
        + Base64.getEncoder().encodeToString(bytes)
        + "\nOPPOPILOT_BYTES\n"
        + "[ \"$(sha256sum "
        + quote(path)
        + " | cut -d' ' -f1)\" = "
        + quote(hash(bytes))
        + " ] || fail 'Staged asset hash mismatch'\n";
  }

  public static String guard() {
    return "set -eu\n"
        + "fail() { echo \"$*\" >&2; exit 1; }\n"
        + "[ \"$(id -u)\" = 0 ] || fail 'Root required'\n"
        + "[ \"$(getprop ro.product.model)\" = OPD2515 ] || fail 'Only OPD2515 is"
        + " supported'\n"
        + Firmware.shellTest()
        + " || fail 'Only "
        + Firmware.SUPPORTED_TEXT
        + " is supported'\n";
  }

  public static String lock(String id) {
    if (!id.matches("[a-z-]+")) throw new IllegalArgumentException("Invalid lock name");
    return "[ ! -L /data/adb/oppopilot ] || fail 'Unsafe state directory'\n"
        + "mkdir -p /data/adb/oppopilot\n"
        + "chmod 700 /data/adb/oppopilot\n"
        + "LOCK=/data/adb/oppopilot/"
        + id
        + ".lock\n"
        + "mkdir \"$LOCK\" || fail 'An operation or recovery lock exists; inspect before"
        + " retrying'\n"
        + "trap 'rm -rf \"$LOCK\"' EXIT\n"
        + "umask 077\n";
  }

  /**
   * Like {@link #lock}, but first waits (up to {@code seconds}) while a boot helper holds the lock
   * for a swap, as the Wi-Fi helper does after a boot or soft reboot. A boot-held lock whose owner
   * process is gone is removed; the helper's own pending marker still records an unfinished swap.
   */
  public static String lockAfterBoot(String id, int seconds) {
    if (!id.matches("[a-z-]+")) throw new IllegalArgumentException("Invalid lock name");
    return "BL=/data/adb/oppopilot/"
        + id
        + ".lock\n"
        + "waited=0\n"
        + "while [ -f \"$BL/boot-owner\" ]; do\n"
        + " owner=$(cat \"$BL/boot-owner\" 2>/dev/null || true)\n"
        + " case \"$owner\" in ''|*[!0-9]*) break ;; esac\n"
        + " if ! kill -0 \"$owner\" 2>/dev/null; then rm -rf \"$BL\"; break; fi\n"
        + " [ \"$waited\" -lt "
        + seconds
        + " ] || fail 'The startup helper is still changing the driver; try again in a minute.'\n"
        + " sleep 1; waited=$((waited + 1))\n"
        + "done\n"
        + lock(id);
  }

  public static String packageName(String value) {
    if (!value.matches("[A-Za-z0-9_]+(\\.[A-Za-z0-9_]+)+"))
      throw new IllegalArgumentException("Invalid package name");
    return value;
  }

  /**
   * Vector bind-mounts its dex2oat wrapper over the real compiler, and the mount outlives a soft
   * reboot. The next daemon then takes the wrapper for the compiler and points the wrapper at
   * itself, so the next app install re-executes it until memory runs out and the kernel panics
   * (JingMatrix/Vector#1039). Unmount every layer first; if one stays, nothing is restarted.
   */
  static final String UNCOVER_DEX2OAT =
      "for bin in dex2oat32 dex2oatd32 dex2oat64 dex2oatd64; do\n"
          + " target=/apex/com.android.art/bin/$bin\n"
          + " for pid in 1 $$; do\n"
          + "  tries=0\n"
          + "  while grep -qs \"zygisk_vector/bin/[^ ]* $target \" \"/proc/$pid/mountinfo\"; do\n"
          + "   [ $tries -lt 8 ] || fail 'Vector still covers the system compiler, so the soft reboot"
          + " was cancelled: installing an app after it could crash the tablet.'\n"
          + "   nsenter -t \"$pid\" -m -- umount -l \"$target\" || true\n"
          + "   tries=$((tries + 1))\n"
          + "  done\n"
          + " done\n"
          + "done\n";

  /**
   * KernelSU soft reboot: uncovers the real dex2oat, then stops any lingering Vector daemon so a
   * duplicate instance cannot crash the new one on startup, then runs {@code ksud soft-reboot} detached so it outlives this root
   * shell. When {@code ksud}'s UAPI version mismatches a late-loaded KernelSU kernel module (where
   * {@code ksud soft-reboot} silently skips with exit 0), falls back to the same userspace-only
   * emulated soft-reboot sequence under KernelSU's BusyBox standalone mode. Ember never runs a full
   * reboot; on a temporary root that would lose root. {@code manual} is shown on refusal.
   */
  public static String softReboot(String manual) {
    String ksud = "/data/adb/ksud";
    String bb = "/data/adb/ksu/bin/busybox";
    String how = manual.replace("'", "");
    return guard()
        + "[ -x " + ksud + " ] || fail 'KernelSU tools not found. " + how + "'\n"
        + ksud + " help soft-reboot >/dev/null 2>&1 || fail 'This KernelSU has no soft reboot"
        + " command. " + how + "'\n"
        + "KU=$(" + ksud + " -V 2>/dev/null | grep -oE 'uapi:[[:space:]]*[0-9]+' | grep -oE '[0-9]+' | head -n 1 || true)\n"
        + "KI=$(" + ksud + " debug info 2>/dev/null | grep -oE '^uapi_version:[[:space:]]*[0-9]+' | grep -oE '[0-9]+' | head -n 1 || true)\n"
        + "EMULATE=0\n"
        + "if [ -n \"$KU\" ] && [ -n \"$KI\" ] && [ \"$KU\" != \"$KI\" ]; then\n"
        + "  [ -x " + bb + " ] || fail 'KernelSU UAPI mismatch (ksud='$KU', kernel='$KI') and busybox not found. " + how + "'\n"
        + "  EMULATE=1\n"
        + "fi\n"
        + UNCOVER_DEX2OAT
        + "setsid sh -c 'sleep 1; "
        + "for p in $(pidof vectord 2>/dev/null); do kill -9 \"$p\" 2>/dev/null || true; done; "
        + "rm -f /data/adb/lspd/.cli_sock 2>/dev/null || true; "
        + "if [ \"$1\" != 1 ]; then exec " + ksud + " soft-reboot; fi; "
        + "export ASH_STANDALONE=1; "
        + "export PATH=/data/adb/ksu/bin:/system/bin:/vendor/bin:$PATH; "
        + "/data/adb/ksu/bin/resetprop sys.boot_completed 0 2>/dev/null || setprop sys.boot_completed 0; "
        + "for d in /data/adb/modules/*; do "
        + "[ -d \"$d\" ] && [ ! -f \"$d/disable\" ] && [ ! -f \"$d/remove\" ] || continue; "
        + "[ -f \"$d/emulated-soft-reboot.sh\" ] && " + bb + " sh \"$d/emulated-soft-reboot.sh\" || true; "
        + "done; "
        + "stop; "
        + "i=0; while [ $i -lt 30 ]; do pidof zygote64 >/dev/null 2>&1 || break; sleep 0.2; i=$((i + 1)); done; "
        + "for d in /data/adb/modules/*; do "
        + "[ -d \"$d\" ] && [ ! -f \"$d/disable\" ] && [ ! -f \"$d/remove\" ] || continue; "
        + "[ -f \"$d/post-fs-data.sh\" ] && " + bb + " sh \"$d/post-fs-data.sh\" || true; "
        + "done; "
        + "start; sleep 0.2; "
        + "for d in /data/adb/modules/*; do "
        + "[ -d \"$d\" ] && [ ! -f \"$d/disable\" ] && [ ! -f \"$d/remove\" ] || continue; "
        + "[ -f \"$d/service.sh\" ] && " + bb + " sh \"$d/service.sh\" </dev/null >/dev/null 2>&1 & "
        + "done; "
        + "for s in /data/adb/service.d/*.sh; do "
        + "[ -f \"$s\" ] && " + bb + " sh \"$s\" </dev/null >/dev/null 2>&1 & "
        + "done' _ \"$EMULATE\" </dev/null >/dev/null 2>&1 &\n"
        + "echo started\n";
  }
}
