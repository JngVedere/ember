// SPDX-License-Identifier: GPL-3.0-only
package dev.mokomis.oppopilot.tools;

import android.content.Context;
import dev.mokomis.oppopilot.core.*;
import java.util.*;

final class DeveloperDashboard {
  static List<DashboardControl> read(Context c, FeatureHost h) throws Exception {
    DeveloperRepository repo = new DeveloperRepository(new AndroidAssets(c), h.root());
    String raw =
        h.root()
            .run(
                Shell.guard()
                    + "if [ -f /data/adb/service.d/oppopilot-debugging.sh ] || [ -f"
                    + " /data/adb/service.d/wireless-debugging.sh ]; then echo yes; else echo no;"
                    + " fi\n"
                    + "if [ -f /data/adb/oppopilot/wifi/keep-adb-wifi ]; then echo yes; else echo"
                    + " no; fi\n"
                    + "if [ -f /data/adb/service.d/oppopilot-dev-options.sh ]; then echo yes; else"
                    + " echo no; fi\n");
    String[] v = raw.trim().split("\\n");
    return Arrays.asList(
        new DashboardControl(
            "Wireless debugging after reboot",
            "Turned back on once Wi-Fi connects after a reboot",
            "Only on approved networks, for paired computers",
            v[0].equals("yes"),
            "developer",
            "Ember's helper turns wireless debugging on after Wi-Fi connects on future boots. It"
                + " doesn't pair a computer or change the current switch.",
            "The startup helper is removed. The current Wireless debugging switch stays as it is.",
            repo::configure)
            .fixes(DeveloperFeature.WIRELESS_DEBUG),
        new DashboardControl(
            "Wireless debugging after Wi-Fi reload",
            "Turned back on after the custom driver reloads",
            "Needs the custom Wi-Fi driver",
            v[1].equals("yes"),
            "developer",
            "The Wi-Fi helper turns wireless debugging back on after it reloads the driver."
                + " Android's approved-network rules still apply.",
            "The Wi-Fi helper stops turning wireless debugging back on.",
            repo::keepAfterReset)
            .fixes(DeveloperFeature.WIRELESS_DEBUG),
        new DashboardControl(
            "Developer options after reboot",
            "Developer options and USB debugging turned back on after a reboot",
            "USB-debugging approval on the tablet still applies",
            v[2].equals("yes"),
            "developer",
            "A startup helper turns Developer options and USB debugging back on after each boot."
                + " It changes nothing right now, and a computer connecting over USB must still be"
                + " approved on the tablet.",
            "The startup helper is removed. The current switches stay as they are.",
            repo::configureDevOptions)
            .fixes(DeveloperFeature.DEVELOPER_OPTIONS));
  }
}
