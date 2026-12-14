// SPDX-License-Identifier: GPL-3.0-only
package dev.mokomis.oppopilot.tools;

import dev.mokomis.oppopilot.core.*;

public final class DeveloperRepository {
  private final AssetSource assets;
  private final RootExecutor root;
  private static final String D = "/data/adb/oppopilot/developer",
      BOOT = "/data/adb/service.d/oppopilot-debugging.sh",
      OLD = "/data/adb/service.d/wireless-debugging.sh",
      DEV_BOOT = "/data/adb/service.d/oppopilot-dev-options.sh";

  public DeveloperRepository(AssetSource assets, RootExecutor root) {
    this.assets = assets;
    this.root = root;
  }

  public String inspect() throws Exception {
    return root.run(
        Shell.guard()
            + "echo \"Wireless-debug switch: $(settings get global adb_wifi_enabled)\"\n[ ! -f "
            + OLD
            + " ] || echo 'Legacy at-boot helper present'\n[ ! -f "
            + BOOT
            + " ] || echo 'Ember at-boot helper present'\n"
            + "[ ! -f /data/adb/oppopilot/wifi/keep-adb-wifi ] || echo 'Managed Wi-Fi reconnect"
            + " recovery configured'\n"
            + "echo \"Developer options: $(settings get global development_settings_enabled),"
            + " USB debugging: $(settings get global adb_enabled)\"\n[ ! -f "
            + DEV_BOOT
            + " ] || echo 'Developer-options at-boot helper present'\n");
  }

  /**
   * Installs or removes a boot helper that turns Developer options and USB debugging back on after
   * a reboot (ColorOS clears both). Backs up and refuses to overwrite a helper changed outside
   * Ember; never changes the switches now, only what happens at the next boot.
   */
  public String configureDevOptions(boolean enabled) throws Exception {
    String prefix =
        Shell.guard()
            + Shell.lock("developer")
            + "D="
            + D
            + "\n[ ! -L \"$D\" ] || fail 'Unsafe developer directory'\n"
            + "mkdir -p \"$D\"\nchmod 700 \"$D\"\n"
            + "if [ -e "
            + DEV_BOOT
            + " ]; then [ -f \"$D/devopts.sha\" ] && [ \"$(sha256sum "
            + DEV_BOOT
            + " | cut -d' ' -f1)\" = \"$(cat \"$D/devopts.sha\")\" ] || fail 'Developer-options"
            + " boot helper changed externally'; fi\n";
    if (enabled)
      prefix +=
          Shell.stage(D + "/devopts.next", assets.read("oppopilot/tools/developer-options.sh"))
              + "chmod 700 \"$D/devopts.next\"\nmv \"$D/devopts.next\" "
              + DEV_BOOT
              + "\nsha256sum "
              + DEV_BOOT
              + " | cut -d' ' -f1 > \"$D/devopts.sha\"\n";
    return root.run(
        prefix
            + (!enabled
                ? "rm -f "
                    + DEV_BOOT
                    + "\nfor p in $(pgrep -f oppopilot-dev-options.sh 2>/dev/null || true); do kill"
                    + " \"$p\" 2>/dev/null || true; done\n"
                : "")
            + "echo 'Developer-options boot recovery saved. The current switches were not"
            + " changed.'\n");
  }

  public String configure(boolean enabled) throws Exception {
    String prefix =
        Shell.guard()
            + Shell.lock("developer")
            + "D="
            + D
            + "\n"
            + "[ ! -L \"$D\" ] || fail 'Unsafe developer directory'\n"
            + "mkdir -p \"$D\"\n"
            + "chmod 700 \"$D\"\n"
            + "if [ -e "
            + BOOT
            + " ]; then [ -f \"$D/boot.sha\" ] && [ \"$(sha256sum "
            + BOOT
            + " | cut -d' ' -f1)\" = \"$(cat \"$D/boot.sha\")\" ] || fail 'Debug boot helper"
            + " changed externally'; fi\n"
            + "if [ -f "
            + OLD
            + " ]; then\n [ ! -L "
            + OLD
            + " ] || fail 'Unsafe legacy debugging helper'\n"
            + " if [ -f \"$D/legacy-boot.sh\" ]; then cmp -s "
            + OLD
            + " \"$D/legacy-boot.sh\" || fail 'Different legacy backup already retained'; else cp"
            + " -p "
            + OLD
            + " \"$D/legacy-boot.sh\"; fi\nfi\n";
    if (enabled)
      prefix +=
          Shell.stage(D + "/boot.next", assets.read("oppopilot/tools/wireless-debugging.sh"))
              + "chmod 700 \"$D/boot.next\"\nmv \"$D/boot.next\" "
              + BOOT
              + "\nsha256sum "
              + BOOT
              + " | cut -d' ' -f1 > \"$D/boot.sha\"\n";
    return root.run(
        prefix
            + "[ ! -f "
            + OLD
            + " ] || rm "
            + OLD
            + "\n"
            + (!enabled
                ? "rm -f "
                    + BOOT
                    + "\nfor path in "
                    + OLD
                    + " "
                    + BOOT
                    + "; do for p in $(pgrep -f \"^([^ ]*/busybox |busybox )?(/system/bin/)?sh"
                    + " $path$\" || true); do kill \"$p\" 2>/dev/null || true; done; done\n"
                : "")
            + "echo 'Boot recovery configuration saved. Current wireless-debug setting"
            + " unchanged.'\n");
  }

  public String keepAfterReset(boolean enabled) throws Exception {
    return root.run(
        Shell.guard()
            + Shell.lockAfterBoot("wifi", 60)
            + "[ -f /data/adb/oppopilot/wifi/ready ] || fail 'Install the Wi-Fi backend first'\n"
            + (enabled ? "touch" : "rm -f")
            + " /data/adb/oppopilot/wifi/keep-adb-wifi\n"
            + "echo 'Reconnect-debug choice saved; no current debugging switch was changed.'\n");
  }
}
