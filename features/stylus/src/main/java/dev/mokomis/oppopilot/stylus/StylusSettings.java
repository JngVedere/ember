// SPDX-License-Identifier: GPL-3.0-only
package dev.mokomis.oppopilot.stylus;

/**
 * Property keys and pure validation rules for Ember's stylus low-latency controls. Pure Java so
 * both the app UI, the system_server Vector hook and JVM tests share the exact same contract.
 */
public final class StylusSettings {
  public static final String PKG_PREFIX = "persist.ember.stylus.p.";
  public static final String UAH_BOOST = "persist.ember.stylus.uah";

  public static final float VSYNC_APP_OFFSET = -2.0f;
  public static final float VSYNC_SF_OFFSET = 2.0f;
  public static final int UAH_EVENT_STYLUS_OPERATE = 157;
  public static final int UAH_TIMEOUT_MS = 10000;

  private StylusSettings() {}

  public static String packagePropertyFor(String packageName) {
    return PKG_PREFIX + Integer.toHexString(packageName.hashCode());
  }

  public static boolean isUahBoostEnabled(String raw) {
    return raw != null && raw.trim().equals("1");
  }
}
