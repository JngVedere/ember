package dev.mokomis.oppopilot.core;

import java.nio.file.*;

/** Vector's stacked dex2oat mounts are gone before a soft reboot starts, or it never starts. */
public final class SoftRebootTest {
  static void check(boolean value, String what) {
    if (!value) throw new AssertionError(what);
  }

  /** Runs the unmount step on a fake mount table, with {@code nsenter} as the stand-in's body. */
  static String run(Path mounts, String nsenter) throws Exception {
    String table = mounts.toString().replace('\\', '/');
    String script =
        "set -eu\nfail() { echo \"$*\"; exit 1; }\nnsenter() { "
            + nsenter.replace("MOUNTS", table)
            + "; }\n"
            + Shell.UNCOVER_DEX2OAT.replace("/proc/$pid/mountinfo", table)
            + "echo restarting\n";
    Process p = new ProcessBuilder("sh", "-s").redirectErrorStream(true).start();
    try (var in = p.getOutputStream()) {
      in.write(script.getBytes());
    }
    String out = new String(p.getInputStream().readAllBytes()).trim();
    return p.waitFor() + " " + out;
  }

  public static void main(String[] args) throws Exception {
    String stock = "10 1 7:38 / /apex/com.android.art ro - erofs /dev/block/loop38 ro\n";
    String layer =
        "11 10 254:9 /adb/modules/zygisk_vector/bin/dex2oat64%s"
            + " /apex/com.android.art/bin/dex2oat64 ro - f2fs x rw\n";
    String stacked = stock + String.format(layer, "") + String.format(layer, "//deleted");
    Path mounts = Files.createTempFile("mountinfo", null);

    Files.writeString(mounts, stacked);
    String result = run(mounts, "sed -i '$d' 'MOUNTS'");
    check(result.equals("0 restarting"), "unmounts and goes on: " + result);
    check(Files.readString(mounts).equals(stock), "every layer unmounted, other mounts kept");

    Files.writeString(mounts, stacked);
    result = run(mounts, "return 1");
    check(result.startsWith("1 Vector still covers"), "refuses when it stays: " + result);
    Files.delete(mounts);

    String reboot = Shell.softReboot("Use KernelSU.");
    int uncover = reboot.indexOf(Shell.UNCOVER_DEX2OAT);
    check(uncover > 0 && uncover < reboot.indexOf("setsid"), "runs before the restart detaches");
    System.out.println("PASS: soft reboot uncovers dex2oat first and refuses when it can't");
  }
}
