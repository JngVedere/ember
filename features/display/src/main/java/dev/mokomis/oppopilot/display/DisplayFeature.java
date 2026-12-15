// SPDX-License-Identifier: GPL-3.0-only
package dev.mokomis.oppopilot.display;

import android.app.AlertDialog;
import android.content.Context;
import android.view.View;
import android.widget.*;
import dev.mokomis.oppopilot.core.*;
import java.util.*;

public final class DisplayFeature implements Feature {
  public static final Fix REFRESH =
      new Fix(
          "display.refresh",
          "Per-app refresh rate",
          "ColorOS picks each app's refresh rate itself, and there's no setting to choose it per"
              + " app.",
          "The panel can run at 60, 120 or 144 Hz, but ColorOS's display service decides the rate"
              + " for each app on its own. Games and streaming apps can end up at a lower rate"
              + " than the panel supports, or switch rates unexpectedly, and ColorOS has no"
              + " per-app control.",
          "A small hook loaded into Android's system framework (through Vector) reads the rate you"
              + " pick for each app and requests that display mode while the app is in the"
              + " foreground. Choices are stored in the same system properties the older Refresh"
              + " Manager used, so existing choices carry over.",
          "Needs Zygisk Next and Vector, with Ember enabled for System Framework, and a KernelSU"
              + " soft reboot. Never enable the old Refresh Manager hook at the same time. This sets the"
              + " screen's refresh rate, not the frame rate the app renders.");

  public static final Fix NETFLIX_HDR =
      new Fix(
          "display.netflix_hdr",
          "Netflix HDR10 / Dolby Vision",
          "The panel and codecs support Dolby Vision and HDR10, but Netflix omits HDR for the"
              + " China OPD2515 model.",
          "OPPO Pad Mini (OPD2515) has Widevine L1 on a locked bootloader, a 1600-nit HDR10/Dolby"
              + " Vision panel, and hardware HEVC/Dolby Vision decoders, yet Netflix's server"
              + " deviceConfig omits HDR flags because OPD2515 is not on Netflix's HDR whitelist.",
          "Inside Netflix's process only (through Vector), Ember overrides Build and ro.product.*"
              + " identity fields to a Netflix HDR-certified model while leaving the real hardware"
              + " Widevine L1 TEE session untouched. Takes effect on the next Netflix launch—no"
              + " reboot needed.",
          "Requires Widevine L1 (keep the bootloader locked) and Netflix in Ember's Vector scope."
              + " After switching presets, clear Netflix app data and sign in again so Netflix"
              + " requests a fresh ESN and deviceConfig. Server acceptance depends on how Netflix"
              + " pairs the spoofed model with this device's Widevine systemId; if Widevine drops"
              + " or playback fails, switch back to Off and clear Netflix data.");

  public String id() {
    return "display";
  }

  public String title() {
    return "Display";
  }

  public String description() {
    return "Per-app refresh rate, Netflix HDR identity and animation speed.";
  }

  public int icon() {
    return R.drawable.op_ic_feature_display;
  }

  public List<Fix> fixes() {
    return Arrays.asList(REFRESH, NETFLIX_HDR);
  }

  public List<Requirement> requirements() {
    return Arrays.asList(
        new Requirement(
            "display.zygisknext",
            false,
            "Zygisk Next",
            "Lets modules such as Vector load code into Android's system processes. KernelSU"
                + " doesn't include this itself.",
            "Tap Download Zygisk Next and save the zip.\n"
                + "Tap Open KernelSU, go to Modules → Install from storage and pick the zip.\n"
                + "Soft reboot when KernelSU asks, then open Ember again.",
            "Download Zygisk Next",
            "https://github.com/Dr-TSNG/ZygiskNext/releases",
            "me.weishu.kernelsu",
            (c, root) -> Requirement.module(root, "zygisksu", "Zygisk Next")),
        new Requirement(
            "display.vector",
            false,
            "Vector",
            "The Xposed framework that loads Ember's per-app refresh rate hook into the system"
                + " framework. Formerly called LSPosed.",
            "Tap Download Vector and save the release zip.\n"
                + "Tap Open KernelSU, go to Modules → Install from storage and pick the zip.\n"
                + "Soft reboot, then open Ember again. Vector has no app icon: its settings open from"
                + " the Vector notification it shows after the soft reboot.",
            "Download Vector",
            "https://github.com/JingMatrix/Vector/releases",
            "me.weishu.kernelsu",
            (c, root) -> Requirement.module(root, "zygisk_vector", "Vector")),
        new Requirement(
            "display.hook",
            false,
            "Ember turned on in Vector",
            "Vector only loads modules you turn on, and only into the processes you choose.",
            "Tap Show Vector's notification, then tap the Vector notification to open its"
                + " settings. If there isn't one, soft reboot once after installing Vector.\n"
                + "Go to Modules → Ember, turn it on and tick System Framework (and System UI, System"
                + " Launcher and Google if you use Google Integrations).\n"
                + "If OPD2515 Refresh Manager is listed there, turn it off.\n"
                + "Do a soft reboot (Ember's side bar, or KernelSU → Reboot → Soft reboot), then open"
                + " Ember again.",
            null,
            null,
            null,
            "Show Vector's notification",
            // Vector has no launcher icon; its settings only open from its notification.
            (c, root) -> root.run(Shell.guard() + "cmd statusbar expand-notifications\n"),
            (c, root) -> new DisplayRepository(root).hookStatus()));
  }

  public List<DashboardControl> dashboard(Context c, FeatureHost h) {
    return Arrays.asList(
        DashboardControl.link(
                "Per-app refresh rate", "Adaptive, 60, 120 or 144 Hz, chosen per app.", "apps")
            .fixes(REFRESH),
        DashboardControl.link(
                "Netflix HDR",
                "Per-app device identity spoof inside Netflix for HDR10 / Dolby Vision.",
                "display")
            .fixes(NETFLIX_HDR));
  }

  private static void renderNetflixHdr(
      Context c,
      LinearLayout box,
      NetflixHdrRepository.Status st,
      NetflixHdrRepository repo,
      FeatureHost h,
      Runnable reload) {
    box.removeAllViews();
    Views.statusRow(
        box,
        "Active preset",
        st.enabled() ? Boolean.TRUE : null,
        NetflixHdrSettings.labelFor(st.presetId));
    Views.statusRow(
        box,
        "Netflix app",
        st.netflixInstalled,
        st.netflixInstalled ? "Installed" : "Not installed");
    Views.statusRow(
        box,
        "Vector scope (Netflix)",
        st.inVectorScope == null ? null : st.vectorReady(),
        st.inVectorScope == null
            ? "Unknown"
            : st.vectorReady()
                ? "Ready"
                : !"enabled".equals(st.emberModule) ? "Ember off in Vector" : "Netflix not ticked");
    String drmLabel =
        st.cryptoProvider.isEmpty()
            ? "Not read yet (open Netflix once)"
            : st.cryptoProvider + (st.systemId.isEmpty() ? "" : " (ID " + st.systemId + ")");
    Views.statusRow(
        box,
        "Netflix Widevine",
        st.cryptoProvider.isEmpty() ? null : st.widevineL1(),
        drmLabel);
    Views.statusRow(
        box,
        "Server HDR flag",
        st.deviceConfig.isEmpty() ? null : st.hasHdrFlag(),
        st.deviceConfig.isEmpty()
            ? "Not read yet"
            : st.hasHdrFlag() ? "Present in deviceConfig" : "Absent in deviceConfig");
    if (!st.esnPrefix.isEmpty()) Views.caption(box, "Observed ESN: " + st.esnPrefix);
    if (!st.lastHookLine.isEmpty()) Views.caption(box, "Vector log: " + st.lastHookLine);

    if (st.netflixInstalled && !st.vectorReady()) {
      Views.primaryButton(
          Views.actions(box),
          "Add Netflix to Vector scope",
          () ->
              h.task(
                  "Updating Vector scope",
                  repo::enableVectorScope,
                  msg -> {
                    h.message(msg);
                    reload.run();
                  }));
    }

    Views.heading(box, "Device preset");
    Views.caption(
        box,
        "Applies only inside Netflix. No reboot needed—picking a preset stops Netflix so its next"
            + " launch uses the new identity.");

    // Off button on its own row, then presets in rows of 2 for readability.
    List<String[]> choices = new ArrayList<>();
    choices.add(new String[] {NetflixHdrSettings.OFF, "Off (stock)"});
    for (NetflixHdrSettings.Profile p : NetflixHdrSettings.PROFILES)
      choices.add(new String[] {p.id, p.label});

    for (int i = 0; i < choices.size(); i += 2) {
      LinearLayout row = Views.actions(box);
      for (int j = i; j < Math.min(i + 2, choices.size()); j++) {
        String id = choices.get(j)[0];
        String label = choices.get(j)[1];
        boolean selected = id.equals(st.presetId);
        Runnable pick =
            () ->
                h.task(
                    "Saving Netflix HDR preset",
                    () -> repo.setPreset(id),
                    msg -> {
                      h.message(msg);
                      reload.run();
                    });
        if (selected) Views.primaryButton(row, "✓ " + label, pick);
        else Views.button(row, label, pick);
      }
    }

    NetflixHdrSettings.Profile active = NetflixHdrSettings.profileFor(st.presetId);
    if (active != null) {
      Views.caption(
          box,
          active.label
              + ": "
              + active.manufacturer
              + " / "
              + active.model
              + " ("
              + active.device
              + ") — "
              + active.note
              + ".");
    }

    if (st.netflixInstalled) {
      LinearLayout footer = Views.actions(box);
      Views.dangerButton(
          footer,
          "Clear Netflix data",
          () ->
              new AlertDialog.Builder(c)
                  .setTitle("Clear Netflix data?")
                  .setMessage(
                      "This signs you out of Netflix and clears downloads so Netflix generates a"
                          + " fresh ESN and downloads a new deviceConfig with the selected preset.")
                  .setPositiveButton(
                      "Clear data",
                      (d, w) ->
                          h.task(
                              "Clearing Netflix data",
                              repo::clearNetflixData,
                              msg -> {
                                h.message(msg);
                                reload.run();
                              }))
                  .setNegativeButton("Cancel", null)
                  .show());
    }
  }

  private static void renderAnimation(
      LinearLayout box, Map<String, String> scales, DisplayRepository repo, FeatureHost h, Runnable reload) {
    box.removeAllViews();
    Set<String> distinct = new HashSet<>();
    for (String v : scales.values()) distinct.add(String.valueOf(Float.parseFloat(v)));
    String current = distinct.size() == 1 ? scales.values().iterator().next() : null;
    Views.statusRow(
        box,
        "Current scale",
        null,
        current == null ? "Mixed: " + String.join(" / ", scales.values()) : current + "×");
    LinearLayout row = Views.actions(box);
    for (String scale : DisplayRepository.ANIMATION_SCALES) {
      boolean on = current != null && Float.parseFloat(current) == Float.parseFloat(scale);
      String label = scale.equals("0") ? "Off" : scale + "×";
      Runnable pick =
          () ->
              h.task(
                  "Setting animation speed",
                  () -> repo.setAnimationScale(scale),
                  r -> {
                    h.message(r);
                    reload.run();
                  });
      if (on) Views.primaryButton(row, "✓ " + label, pick);
      else Views.button(row, label, pick);
    }
    Views.caption(
        box,
        "At 0.25× or lower the Circle to Search hold animation finishes early; set Hold time on"
            + " Google Integrations to match.");
  }

  public View createPage(Context c, FeatureHost h) {
    LinearLayout l = Views.page(c);
    DisplayRepository repo = new DisplayRepository(h.root());
    NetflixHdrRepository netflixRepo = new NetflixHdrRepository(h.root());
    TextView[] status = new TextView[1];
    Runnable[] readNetflix = new Runnable[1];
    Runnable read =
        () -> {
          h.task("Reading display state", repo::inspect, out -> status[0].setText(out.trim()));
          if (readNetflix[0] != null) readNetflix[0].run();
        };
    Views.header(l, title(), description(), read);
    LinearLayout card = Views.fixCard(l, REFRESH);
    Views.primaryButton(Views.actions(card), "Choose apps", () -> h.openFeature("apps"));

    LinearLayout netflixCard = Views.fixCard(l, NETFLIX_HDR);
    LinearLayout netflixState = new LinearLayout(c);
    netflixState.setOrientation(LinearLayout.VERTICAL);
    netflixCard.addView(netflixState);
    readNetflix[0] =
        () ->
            h.task(
                "Reading Netflix HDR state",
                netflixRepo::read,
                st -> renderNetflixHdr(c, netflixState, st, netflixRepo, h, readNetflix[0]));
    readNetflix[0].run();

    LinearLayout setup = Views.card(l);
    Views.title(setup, "One-time setup");
    Views.body(
        setup,
        "1.  In Vector, turn off OPD2515 Refresh Manager if it's installed.\n"
            + "2.  Turn on Ember with System Framework in its scope (Google Integrations adds more).\n"
            + "3.  Soft reboot when convenient, then open an app you've set and check its rate.");
    Views.callout(
        setup,
        Views.Tone.WARNING,
        null,
        "Never run both refresh hooks together. Ember doesn't change Vector's settings or"
            + " reboot for you; soft reboot from the side bar when you're ready.");

    LinearLayout anim = Views.card(l);
    Views.title(anim, "Animation speed");
    Views.body(
        anim,
        "Android's window, transition and animator scales (also in Developer options). Lower is"
            + " snappier. Applies straight away, no soft reboot. ColorOS can reset them when some"
            + " display or performance settings change; check here if animations slow down again.");
    LinearLayout animState = new LinearLayout(c);
    animState.setOrientation(LinearLayout.VERTICAL);
    anim.addView(animState);
    Runnable[] readAnim = new Runnable[1];
    readAnim[0] =
        () ->
            h.task(
                "Reading animation speed",
                repo::animationScales,
                scales -> renderAnimation(animState, scales, repo, h, readAnim[0]));
    readAnim[0].run();

    LinearLayout state = Views.card(l);
    Views.title(state, "What's running now");
    Views.body(
        state,
        "Installed modules and the display's current mode. A module being present doesn't prove"
            + " the hook loaded; compare the active rate with an app you've set.");
    status[0] = Views.output(state, "Not read yet.");
    read.run();
    return Views.scroll(l);
  }
}
