// SPDX-License-Identifier: GPL-3.0-only
package dev.mokomis.oppopilot.audio;

import java.util.*;
import java.util.regex.*;

/**
 * Settings for the system_server audio hooks: granular media-volume steps and the volume-up key
 * suppressor. Stored as root-set {@code persist.ember.audio.*} properties, read live by the hooks
 * (see {@code hook/AudioModuleEntry}) and set from the Audio page and the quick-settings tile. No
 * Android types, so the parsing/validation is covered by JVM tests. Unset or invalid reads as the
 * default (off), so a hook never acts on a value Ember didn't write.
 */
public final class AudioSettings {
  private AudioSettings() {}

  public static final String PREFIX = "persist.ember.audio.";

  /** Media-volume key step count; 0 keeps ColorOS's stock stepping. */
  public static final String STEPS = PREFIX + "steps";

  /** 1 drops the Volume-Up key in system_server; 0 leaves it normal. */
  public static final String VOLUP = PREFIX + "volup";

  /** The step count "granular volume" turns on (100 presses across the range). */
  public static final int GRANULAR_STEPS = 100;

  public static final int MIN_STEPS = 20, MAX_STEPS = 200;

  public static final List<String> KEYS = Collections.unmodifiableList(Arrays.asList(STEPS, VOLUP));

  public static int defaultValue(String key) {
    known(key);
    return 0;
  }

  public static boolean valid(String key, int value) {
    known(key);
    if (key.equals(VOLUP)) return value == 0 || value == 1;
    // STEPS: 0 (off) or a sane step count.
    return value == 0 || (value >= MIN_STEPS && value <= MAX_STEPS);
  }

  /** Throws unless a value may be written for a key. Call before any shell interpolation. */
  public static void check(String key, int value) {
    if (!valid(key, value))
      throw new IllegalArgumentException("Unsupported value " + value + " for " + key);
  }

  /** A raw property value as the hooks read it: unset, malformed or out of range → default. */
  public static int value(String key, String raw) {
    if (raw != null && raw.matches("\\d{1,4}")) {
      int v = Integer.parseInt(raw);
      if (valid(key, v)) return v;
    }
    return defaultValue(key);
  }

  /** Reads `getprop` output into key → raw value for Ember's audio properties only. */
  public static Map<String, String> parseGetprop(String out) {
    Map<String, String> raw = new HashMap<>();
    Matcher m =
        Pattern.compile(
                "^\\[(" + Pattern.quote(PREFIX) + "[a-z]+)\\]: \\[([^\\]]*)\\]$", Pattern.MULTILINE)
            .matcher(out);
    while (m.find()) if (KEYS.contains(m.group(1))) raw.put(m.group(1), m.group(2));
    return raw;
  }

  private static void known(String key) {
    if (!KEYS.contains(key)) throw new IllegalArgumentException("Unknown audio setting");
  }
}
