// SPDX-License-Identifier: GPL-3.0-only
package dev.mokomis.oppopilot.display;

import dev.mokomis.oppopilot.core.*;
import java.util.*;
import java.util.regex.*;

/**
 * Reads and writes the Netflix HDR spoof setting, manages Vector's scope for Netflix, and inspects
 * Netflix's non-sensitive DRM/deviceConfig state without ever reading account tokens or cookies.
 */
public final class NetflixHdrRepository {
  private static final String EMBER = "dev.mokomis.oppopilot";
  private static final String NETFLIX = NetflixHdrSettings.NETFLIX_PACKAGE;
  private static final String PREFS = "/data/data/" + NETFLIX + "/shared_prefs/nfxpref.xml";

  private static final String VECTOR_CLI =
      "APK=/data/adb/modules/zygisk_vector/daemon.apk\n"
          + "vcli() { [ -f \"$APK\" ] || return 0; /system/bin/app_process"
          + " -Djava.class.path=\"$APK\" /system/bin --nice-name=VectorCli"
          + " org.matrix.vector.daemon.Cli \"$@\" 2>/dev/null || true; }\n";

  private final RootExecutor root;

  public NetflixHdrRepository(RootExecutor root) {
    this.root = root;
  }

  public static final class Status {
    public final String presetId;
    public final boolean netflixInstalled;
    /** Vector's state for Ember ("enabled", "disabled", "absent"), or null when unreadable. */
    public final String emberModule;
    /** Whether com.netflix.mediaclient is in Ember's Vector scope, or null when unreadable. */
    public final Boolean inVectorScope;
    /** Last "Netflix HDR spoof active: ..." line from Vector's log, or empty. */
    public final String lastHookLine;
    /** Widevine provider from Netflix prefs (e.g. WIDEVINE_L1), or empty. */
    public final String cryptoProvider;
    /** Widevine systemId from Netflix prefs (e.g. 40625), or empty. */
    public final String systemId;
    /** Device prefix extracted from Netflix ESN (up to systemId; unique serial omitted), or empty. */
    public final String esnPrefix;
    /** Raw deviceConfig JSON string from Netflix prefs, or empty. */
    public final String deviceConfig;

    Status(
        String presetId,
        boolean netflixInstalled,
        String emberModule,
        Boolean inVectorScope,
        String lastHookLine,
        String cryptoProvider,
        String systemId,
        String esnPrefix,
        String deviceConfig) {
      this.presetId = presetId;
      this.netflixInstalled = netflixInstalled;
      this.emberModule = emberModule;
      this.inVectorScope = inVectorScope;
      this.lastHookLine = lastHookLine;
      this.cryptoProvider = cryptoProvider;
      this.systemId = systemId;
      this.esnPrefix = esnPrefix;
      this.deviceConfig = deviceConfig;
    }

    public boolean enabled() {
      return !NetflixHdrSettings.OFF.equals(presetId);
    }

    public boolean widevineL1() {
      return "WIDEVINE_L1".equals(cryptoProvider);
    }

    public boolean hasHdrFlag() {
      String lower = deviceConfig.toLowerCase(Locale.ROOT);
      return lower.contains("hdr") || lower.contains("dolbyvision") || lower.contains("dolby_vision");
    }

    public boolean vectorReady() {
      return "enabled".equals(emberModule) && Boolean.TRUE.equals(inVectorScope);
    }
  }

  public Status read() throws Exception {
    return parse(
        root.run(
            Shell.guard()
                + VECTOR_CLI
                + "echo @@prop\n"
                + "getprop "
                + NetflixHdrSettings.PROP
                + "\n"
                + "echo @@installed\n"
                + "if pm list packages "
                + NETFLIX
                + " | grep -qx 'package:"
                + NETFLIX
                + "'; then echo yes; else echo no; fi\n"
                + "echo @@modules\n"
                + "vcli --json modules ls\n"
                + "echo @@scope\n"
                + "vcli --json scope ls "
                + EMBER
                + "\n"
                + "echo @@log\n"
                + "vcli log cat | grep -F 'Netflix HDR spoof' | tail -n 5 || true\n"
                + "echo @@prefs\n"
                + "if [ -f "
                + PREFS
                + " ]; then\n"
                + " grep -E 'name=\"(nf_drm_crypto_provider|nf_drm_system_id|nf_drm_esn|deviceConfig)\"' "
                + PREFS
                + " || true\n"
                + "fi\n"));
  }

  static Status parse(String out) {
    Map<String, List<String>> s = sections(out);
    String presetId = NetflixHdrSettings.normalize(first(s, "prop", ""));
    boolean installed = "yes".equals(first(s, "installed", "no"));
    Map<String, String> modules = listing(s.get("modules"), "PACKAGE", "STATUS");
    Map<String, String> scope = listing(s.get("scope"), "APP_PACKAGE", "USER_ID");
    String ember = modules == null ? null : modules.getOrDefault(EMBER, "absent");
    Boolean inScope = scope == null ? null : scope.containsKey(NETFLIX);
    List<String> logLines = s.getOrDefault("log", Collections.emptyList());
    String lastHook = "";
    for (int i = logLines.size() - 1; i >= 0; i--) {
      int idx = logLines.get(i).indexOf("Netflix HDR spoof");
      if (idx >= 0) {
        lastHook = logLines.get(i).substring(idx).trim();
        break;
      }
    }
    String crypto = "", sysId = "", esnPrefix = "", devCfg = "";
    for (String line : s.getOrDefault("prefs", Collections.emptyList())) {
      String val = xmlStringValue(line, "nf_drm_crypto_provider");
      if (val != null) crypto = val;
      val = xmlStringValue(line, "nf_drm_system_id");
      if (val != null) sysId = val;
      val = xmlStringValue(line, "nf_drm_esn");
      if (val != null) esnPrefix = redactEsn(val);
      val = xmlStringValue(line, "deviceConfig");
      if (val != null) devCfg = val.replace("&quot;", "\"");
    }
    return new Status(presetId, installed, ember, inScope, lastHook, crypto, sysId, esnPrefix, devCfg);
  }

  /** Keeps only the non-unique ESN prefix (up through model and systemId), dropping the device hash. */
  static String redactEsn(String esn) {
    if (esn == null || esn.isEmpty()) return "";
    // e.g. NFANDROID1-PXA-T-OPPO=OPD2515-40625-<long unique device id>
    Matcher m = Pattern.compile("^([^\\s]+-[0-9]{4,8})-.*$").matcher(esn.trim());
    return m.matches() ? m.group(1) : esn.substring(0, Math.min(esn.length(), 40));
  }

  private static String xmlStringValue(String line, String name) {
    String prefix = "name=\"" + name + "\">";
    int start = line.indexOf(prefix);
    if (start < 0) return null;
    int end = line.indexOf("</string>", start + prefix.length());
    if (end < 0) return null;
    return line.substring(start + prefix.length(), end).trim();
  }

  /**
   * Saves the selected Netflix HDR spoof preset (or clears it for {@link NetflixHdrSettings#OFF}),
   * reads it back, rolls back on mismatch, and force-stops Netflix so the next launch uses it.
   */
  public String setPreset(String presetId) throws Exception {
    NetflixHdrSettings.check(presetId);
    String value = NetflixHdrSettings.OFF.equals(presetId) ? "" : presetId;
    root.run(
        Shell.guard()
            + Shell.lock("display")
            + "K="
            + NetflixHdrSettings.PROP
            + "\nold=$(getprop \"$K\")\n"
            + "setprop \"$K\" "
            + Shell.quote(value)
            + "\n[ \"$(getprop \"$K\")\" = "
            + Shell.quote(value)
            + " ] || { setprop \"$K\" \"$old\"; fail 'Could not save Netflix HDR preset.'; }\n"
            + "am force-stop "
            + NETFLIX
            + " 2>/dev/null || true\n"
            + "echo saved\n");
    return NetflixHdrSettings.OFF.equals(presetId)
        ? "Netflix HDR spoof turned off and Netflix stopped."
        : "Saved "
            + NetflixHdrSettings.labelFor(presetId)
            + " and stopped Netflix. Clear Netflix data if HDR doesn't refresh.";
  }

  /**
   * Adds {@code com.netflix.mediaclient/0} to Ember's existing Vector scope without removing any
   * existing entries, and verifies readback. Takes effect on the next Netflix launch (no reboot).
   */
  public String enableVectorScope() throws Exception {
    root.run(
        Shell.guard()
            + Shell.lock("display")
            + VECTOR_CLI
            + "[ -f \"$APK\" ] || fail 'Vector is not installed.'\n"
            + "pm list packages "
            + NETFLIX
            + " | grep -qx 'package:"
            + NETFLIX
            + "' || fail 'Netflix is not installed.'\n"
            + "vcli modules enable "
            + EMBER
            + " >/dev/null\n"
            + "cur=$(vcli --json scope ls "
            + EMBER
            + " | tr -d ' \\n' | grep -oE"
            + " '\"APP_PACKAGE\":\"[A-Za-z0-9._]+\",\"USER_ID\":[0-9]+' | sed -E"
            + " 's/\"APP_PACKAGE\":\"([^\"]+)\",\"USER_ID\":([0-9]+)/\\1\\/\\2/' || true)\n"
            + "list=$(printf '%s\\n' $cur "
            + NETFLIX
            + "/0 | sort -u | tr '\\n' ' ')\n"
            + "vcli scope set "
            + EMBER
            + " $list >/dev/null\n"
            + "after=$(vcli --json scope ls "
            + EMBER
            + " | tr -d ' \\n')\n"
            + "printf '%s' \"$after\" | grep -q '\"APP_PACKAGE\":\""
            + NETFLIX
            + "\"' || fail 'Vector did not save Netflix in Ember'\"'\"'s scope.'\n"
            + "am force-stop "
            + NETFLIX
            + " 2>/dev/null || true\n"
            + "echo ok\n",
        60);
    return "Netflix added to Ember's Vector scope and stopped. No reboot required.";
  }

  /**
   * Clears Netflix's app data so it generates a fresh ESN and downloads a fresh {@code
   * deviceConfig} from Netflix's servers. Requires explicit user confirmation in the UI.
   */
  public String clearNetflixData() throws Exception {
    root.run(
        Shell.guard()
            + Shell.lock("display")
            + "pm list packages "
            + NETFLIX
            + " | grep -qx 'package:"
            + NETFLIX
            + "' || fail 'Netflix is not installed.'\n"
            + "pm clear "
            + NETFLIX
            + " | grep -qi 'Success' || fail 'Could not clear Netflix app data.'\n"
            + "echo ok\n");
    return "Netflix data cleared. Open Netflix and sign in again to check Playback Specification.";
  }

  private static Map<String, List<String>> sections(String out) {
    Map<String, List<String>> sections = new HashMap<>();
    List<String> current = null;
    for (String line : out.split("\n")) {
      line = line.trim();
      if (line.startsWith("@@")) sections.put(line.substring(2), current = new ArrayList<>());
      else if (current != null && !line.isEmpty()) current.add(line);
    }
    return sections;
  }

  private static String first(Map<String, List<String>> s, String key, String def) {
    List<String> v = s.get(key);
    return v == null || v.isEmpty() ? def : v.get(0);
  }

  private static Map<String, String> listing(
      List<String> lines, String keyField, String valueField) {
    if (lines == null) return null;
    String json = String.join("\n", lines);
    if (!Pattern.compile("\"success\"\\s*:\\s*true").matcher(json).find()) return null;
    Map<String, String> rows = new HashMap<>();
    Matcher entry = Pattern.compile("\\{[^{}]*\\}").matcher(json);
    while (entry.find()) {
      String key = field(entry.group(), keyField), value = field(entry.group(), valueField);
      if (key != null && value != null) rows.put(key, value);
    }
    return rows;
  }

  private static String field(String object, String name) {
    Matcher m =
        Pattern.compile("\"" + Pattern.quote(name) + "\"\\s*:\\s*(?:\"([^\"]*)\"|([^,}\\s]+))")
            .matcher(object);
    return !m.find() ? null : m.group(1) != null ? m.group(1) : m.group(2);
  }
}
