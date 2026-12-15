package dev.mokomis.oppopilot.display;

import dev.mokomis.oppopilot.core.*;

public final class NetflixHdrTest {
  public static void main(String[] args) throws Exception {
    // 1. Validation: unknown or shell-injecting preset IDs must fail before touching root.
    NetflixHdrRepository neverRoot =
        new NetflixHdrRepository(
            new RootExecutor(
                () -> {
                  throw new AssertionError("root must not run for invalid preset");
                }));
    for (String bad : new String[] {null, "", "OPPO", "oppo_find_n3; reboot", "../evil", "pixel"}) {
      try {
        neverRoot.setPreset(bad);
        throw new AssertionError("accepted invalid preset: " + bad);
      } catch (IllegalArgumentException expected) {
      }
    }
    if (NetflixHdrSettings.profileFor(null) != null
        || NetflixHdrSettings.profileFor("") != null
        || NetflixHdrSettings.profileFor("unknown_model") != null
        || NetflixHdrSettings.profileFor("off") != null) {
      throw new AssertionError("invalid/off raw values must map to null profile");
    }
    if (NetflixHdrSettings.profileFor("oppo_find_n3") == null)
      throw new AssertionError("expected oppo_find_n3 profile");

    // 2. Shell syntax: every writer and reader script must pass `sh -n`.
    NetflixHdrRepository syntax =
        new NetflixHdrRepository(
            new RootExecutor(
                () -> new ProcessBuilder("sh", "-n").redirectErrorStream(true).start()));
    syntax.setPreset(NetflixHdrSettings.OFF);
    for (NetflixHdrSettings.Profile p : NetflixHdrSettings.PROFILES) syntax.setPreset(p.id);
    syntax.enableVectorScope();
    syntax.clearNetflixData();
    NetflixHdrRepository.Status empty = syntax.read();
    if (empty.enabled() || empty.netflixInstalled || empty.vectorReady() || empty.widevineL1())
      throw new AssertionError("empty read must default safely off");

    // 3. ESN redaction: keep model + systemId, never leak the unique device hash.
    String fullEsn =
        "NFANDROID1-PXA-T-OPPO=OPD2515-40625-0202D3TBE52J6Q1EEITTCFHVRGF9H96F4QKLER94NOENGANRHK";
    String redacted = NetflixHdrRepository.redactEsn(fullEsn);
    if (!redacted.equals("NFANDROID1-PXA-T-OPPO=OPD2515-40625"))
      throw new AssertionError("unexpected redacted ESN: " + redacted);

    // 4. Parse realistic OPD2515 output (L1 intact, no HDR flag, Netflix not yet in Vector scope).
    String stockOut =
        "@@prop\n\n"
            + "@@installed\nyes\n"
            + "@@modules\n{\"data\":[{\"PACKAGE\":\"dev.mokomis.oppopilot\",\"UID\":10344,\"STATUS\":\"enabled\"}],\"success\":true}\n"
            + "@@scope\n{\"data\":[{\"APP_PACKAGE\":\"system\",\"USER_ID\":0}],\"success\":true}\n"
            + "@@log\n"
            + "@@prefs\n"
            + "    <string name=\"nf_drm_crypto_provider\">WIDEVINE_L1</string>\n"
            + "    <string name=\"nf_drm_system_id\">40625</string>\n"
            + "    <string name=\"nf_drm_esn\">"
            + fullEsn
            + "</string>\n"
            + "    <string name=\"deviceConfig\">{&quot;enableWidevineL1&quot;:true,&quot;enableAV1&quot;:true}</string>\n";
    NetflixHdrRepository.Status st = NetflixHdrRepository.parse(stockOut);
    if (st.enabled()
        || !st.netflixInstalled
        || !st.widevineL1()
        || !"40625".equals(st.systemId)
        || st.hasHdrFlag()
        || st.vectorReady()
        || !Boolean.FALSE.equals(st.inVectorScope)
        || !"NFANDROID1-PXA-T-OPPO=OPD2515-40625".equals(st.esnPrefix)) {
      throw new AssertionError("stock parse mismatch");
    }

    // 5. Parse active spoof with HDR flag + Vector scope + Vector log line.
    String hdrOut =
        "@@prop\noppo_find_n3\n"
            + "@@installed\nyes\n"
            + "@@modules\n{\"data\":[{\"PACKAGE\":\"dev.mokomis.oppopilot\",\"UID\":10344,\"STATUS\":\"enabled\"}],\"success\":true}\n"
            + "@@scope\n{\"data\":[{\"APP_PACKAGE\":\"com.netflix.mediaclient\",\"USER_ID\":0}],\"success\":true}\n"
            + "@@log\n[ I/VectorContext ] dev.mokomis.oppopilot: Netflix HDR spoof active: oppo_find_n3 (OPPO/CPH2499)\n"
            + "@@prefs\n"
            + "    <string name=\"nf_drm_crypto_provider\">WIDEVINE_L1</string>\n"
            + "    <string name=\"nf_drm_system_id\">40625</string>\n"
            + "    <string name=\"deviceConfig\">{&quot;enableWidevineL1&quot;:true,&quot;hdr10&quot;:true}</string>\n";
    NetflixHdrRepository.Status hdr = NetflixHdrRepository.parse(hdrOut);
    if (!hdr.enabled()
        || !"oppo_find_n3".equals(hdr.presetId)
        || !hdr.vectorReady()
        || !hdr.hasHdrFlag()
        || !hdr.lastHookLine.startsWith("Netflix HDR spoof active: oppo_find_n3")) {
      throw new AssertionError("active HDR parse mismatch: " + hdr.lastHookLine);
    }

    // 6. Vector CLI error must report unknown scope (null), never silently ready.
    NetflixHdrRepository.Status cliErr =
        NetflixHdrRepository.parse(
            "@@prop\noppo_find_n3\n@@installed\nyes\n@@modules\nConnection refused\n@@scope\nConnection refused\n");
    if (cliErr.inVectorScope != null || cliErr.vectorReady())
      throw new AssertionError("CLI error must produce unknown scope");

    System.out.println("PASS: Netflix HDR preset validation, shell syntax, ESN redaction and parsing");
  }
}
