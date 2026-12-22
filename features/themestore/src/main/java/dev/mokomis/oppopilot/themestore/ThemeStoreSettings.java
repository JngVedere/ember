// SPDX-License-Identifier: GPL-3.0-only
package dev.mokomis.oppopilot.themestore;

import java.util.*;
import java.util.regex.*;

/**
 * Settings and pure contract rules for Ember's Theme Store ({@code com.heytap.themestore}) hooks.
 * Free of Android types so the page, the Vector hook entry and the JVM tests share one set of
 * property names, validation rules, error codes and broadcast actions.
 *
 * <p>Every switch defaults to off. An unset, malformed or out-of-range property reads as off, so a
 * hook never acts on a value Ember didn't write.
 */
public final class ThemeStoreSettings {
  private ThemeStoreSettings() {}

  public static final String PACKAGE = "com.heytap.themestore";
  public static final String PREFIX = "persist.ember.themestore.";

  /** Pass client-side China-region checks when signed in with a non-CN account. */
  public static final String REGION = PREFIX + "region";

  /** Allow unsigned local {@code .theme} packages by turning KeyInfo failure -52/-54 into 0. */
  public static final String LOCAL = PREFIX + "local";

  /** Skip trial-expiry alarm scheduling and ignore the five trial-expiry broadcasts. */
  public static final String TRIAL = PREFIX + "trial";

  /** Block Theme Store self-updates and non-root/non-shell package installs of Theme Store. */
  public static final String NO_UPDATE = PREFIX + "noupdate";

  public static final List<String> KEYS =
      Collections.unmodifiableList(Arrays.asList(REGION, LOCAL, TRIAL, NO_UPDATE));

  /** {@code PackageManager.INSTALL_FAILED_ABORTED}, used when rejecting external updates. */
  public static final int INSTALL_FAILED_ABORTED = -115;

  /** Broadcast actions ignored by {@code ThemeTrialExpireReceiver.onReceive} while trial is on. */
  public static final Set<String> TRIAL_EXPIRE_ACTIONS =
      Collections.unmodifiableSet(
          new LinkedHashSet<>(
              Arrays.asList(
                  "com.nearme.themespace.action.THEME_TRIAL_EXPIRE",
                  "com.nearme.themespace.action.FONT_TRIAL_EXPIRE",
                  "com.nearme.themespace.action.LIVE_WP_TRIAL_EXPIRE",
                  "com.nearme.themespace.action.SKU_SYSTEMUI_TRIAL_EXPIRE",
                  "com.nearme.themespace.action.SKU_LOCKSCREEN_TRIAL_EXPIRE")));

  /** KeyInfo check failure codes (-52 ciphertext null, -54 sub-resource MD5 mismatch). */
  public static final int CODE_CIPHERTEXT_NULL = -52;

  public static final int CODE_MD5_MISMATCH = -54;

  public static boolean valid(String key, int value) {
    known(key);
    return value == 0 || value == 1;
  }

  /** Throws unless {@code key} and {@code value} may be written. Call before shell interpolation. */
  public static void check(String key, int value) {
    if (!valid(key, value)) {
      throw new IllegalArgumentException("Unsupported value " + value + " for " + key);
    }
  }

  /** Raw property value as the hooks read it: anything other than {@code "1"} reads as 0 (off). */
  public static int value(String key, String raw) {
    known(key);
    return "1".equals(raw) ? 1 : 0;
  }

  public static boolean enabled(String key, String raw) {
    return value(key, raw) == 1;
  }

  public static boolean isLocalKeyBypassCode(int code) {
    return code == CODE_CIPHERTEXT_NULL || code == CODE_MD5_MISMATCH;
  }

  public static boolean isTrialExpireAction(String action) {
    return action != null && TRIAL_EXPIRE_ACTIONS.contains(action);
  }

  public static boolean isTargetPackage(String packageName) {
    return PACKAGE.equals(packageName);
  }

  /**
   * Returns {@code true} when an install session targeting Theme Store should be blocked while
   * {@link #NO_UPDATE} is on. Allows {@code root} (appId 0) and {@code shell} / {@code adb install}
   * (appId 2000) so manual installs and downgrades remain possible.
   */
  public static boolean shouldBlockInstallerUid(int callingUid) {
    if (callingUid < 0) return true;
    int appId = callingUid % 100000;
    return appId != 0 && appId != 2000;
  }

  /** Reads {@code getprop} output into key → raw value for Ember's Theme Store properties only. */
  public static Map<String, String> parseGetprop(String out) {
    Map<String, String> raw = new HashMap<>();
    if (out == null) return raw;
    Matcher m =
        Pattern.compile(
                "^\\[(" + Pattern.quote(PREFIX) + "[a-z]+)\\]: \\[([^\\]]*)\\]$", Pattern.MULTILINE)
            .matcher(out);
    while (m.find()) {
      if (KEYS.contains(m.group(1))) raw.put(m.group(1), m.group(2));
    }
    return raw;
  }

  /** Effective values: what the hooks would act on for this {@code getprop} map. */
  public static Map<String, Integer> effective(Map<String, String> raw) {
    Map<String, Integer> out = new LinkedHashMap<>();
    for (String key : KEYS) out.put(key, value(key, raw == null ? null : raw.get(key)));
    return out;
  }

  private static void known(String key) {
    if (!KEYS.contains(key)) throw new IllegalArgumentException("Unknown Theme Store setting");
  }
}
