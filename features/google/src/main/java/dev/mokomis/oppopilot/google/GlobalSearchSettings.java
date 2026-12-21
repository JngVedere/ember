// SPDX-License-Identifier: GPL-3.0-only
package dev.mokomis.oppopilot.google;

import dev.mokomis.oppopilot.core.Shell;
import java.util.*;

/**
 * Configuration and intent-matching rules for redirecting ColorOS Global Search
 * ({@code com.heytap.quicksearchbox}) to a user-chosen replacement search app. Pure Java so JVM
 * tests verify both validation and intent matching.
 */
public final class GlobalSearchSettings {
  private GlobalSearchSettings() {}

  public static final String PROP = "persist.ember.google.search_pkg";
  public static final String STOCK_PKG = "com.heytap.quicksearchbox";
  public static final String BUILTIN_PKG = "dev.mokomis.oppopilot";
  public static final String BUILTIN_ACTIVITY =
      "dev.mokomis.oppopilot.google.search.QuickSearchActivity";

  public static final class Candidate {
    public final String pkg;
    public final String label;

    Candidate(String pkg, String label) {
      this.pkg = pkg;
      this.label = label;
    }
  }

  public static final List<Candidate> CANDIDATES =
      Collections.unmodifiableList(
          Arrays.asList(
              new Candidate(BUILTIN_PKG, "Ember Quick Search"),
              new Candidate("com.google.android.googlequicksearchbox", "Google"),
              new Candidate("rk.android.app.pixelsearch", "Pixel Search"),
              new Candidate("de.mm20.launcher2.release", "Kvaesitso")));

  /** Validates a redirect target package (empty string means Off / stock ColorOS). */
  public static void check(String pkg) {
    if (pkg == null || pkg.isEmpty()) return;
    Shell.packageName(pkg);
    if (STOCK_PKG.equals(pkg)) {
      throw new IllegalArgumentException("Cannot redirect Global Search to itself.");
    }
  }

  public static String normalize(String raw) {
    if (raw == null) return "";
    String s = raw.trim();
    if (s.isEmpty() || STOCK_PKG.equals(s)) return "";
    try {
      Shell.packageName(s);
      return s;
    } catch (IllegalArgumentException e) {
      return "";
    }
  }

  public static String labelFor(String pkg) {
    String norm = normalize(pkg);
    if (norm.isEmpty()) return "Off (stock ColorOS)";
    for (Candidate c : CANDIDATES) if (c.pkg.equals(norm)) return c.label;
    return norm;
  }

  /**
   * Returns true if an activity launch intent represents a ColorOS Global Search / Dock Search
   * trigger that should be redirected.
   */
  public static boolean isGlobalSearchIntent(
      String action, String pkg, String componentPkg, String componentCls, String scheme) {
    // Never hijack ColorOS search-bar settings screen.
    if (componentCls != null && componentCls.contains("SettingsActivity")) return false;
    if ("android.search.action.GLOBAL_SEARCH".equals(action)
        || "android.search.action.DOCK_SEARCH".equals(action)) {
      return true;
    }
    if (STOCK_PKG.equals(pkg) || STOCK_PKG.equals(componentPkg)) {
      return true;
    }
    if ("gs".equals(scheme) && "android.intent.action.VIEW".equals(action)) {
      return true;
    }
    return false;
  }
}
