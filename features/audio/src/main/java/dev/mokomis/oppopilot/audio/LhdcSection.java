// SPDX-License-Identifier: GPL-3.0-only
package dev.mokomis.oppopilot.audio;

import android.content.Context;
import android.text.InputType;
import android.widget.*;
import dev.mokomis.oppopilot.core.*;
import java.util.*;

/**
 * The LHDC card on the Audio page. Choices are collected locally and written in one confirmed save,
 * so several headphones can be added before Bluetooth has to be restarted once.
 */
final class LhdcSection {
  private LhdcSection() {}

  static void add(LinearLayout page, Context c, FeatureHost h) {
    LhdcRepository repo = new LhdcRepository(new AndroidAssets(c), h.root());
    LinearLayout card = Views.fixCard(page, AudioFeature.LHDC);
    LinearLayout body = new LinearLayout(c);
    body.setOrientation(LinearLayout.VERTICAL);
    card.addView(body);
    Runnable[] read = new Runnable[1];
    // The initial read runs on its own thread, not h.task: the Audio page fires several reads while
    // it builds and h.task drops all but the first while busy, which would leave this card empty
    // (now that it's last on the page). Saves/restarts below still go through h.task when idle.
    read[0] =
        () -> {
          body.removeAllViews();
          Views.caption(body, "Reading…");
          new Thread(
                  () -> {
                    LhdcRepository.State s = null;
                    String error = null;
                    try {
                      s = repo.read();
                    } catch (Exception e) {
                      error = e.getMessage() == null ? e.toString() : e.getMessage();
                    }
                    final LhdcRepository.State state = s;
                    final String err = error;
                    body.post(
                        () -> {
                          if (state == null) {
                            body.removeAllViews();
                            Views.caption(body, "Couldn't read the LHDC allowlist: " + err);
                            Views.button(Views.actions(body), "Retry", read[0]);
                          } else {
                            render(body, state, new TreeSet<>(state.prefixes), repo, h, read[0]);
                          }
                        });
                  },
                  "ember-lhdc-read")
              .start();
        };
    read[0].run();
  }

  private static void render(
      LinearLayout body,
      LhdcRepository.State s,
      Set<String> draft,
      LhdcRepository repo,
      FeatureHost h,
      Runnable reload) {
    Context c = body.getContext();
    body.removeAllViews();
    Runnable redraw = () -> render(body, s, draft, repo, h, reload);
    boolean changed = !draft.equals(new TreeSet<>(s.prefixes));

    boolean active = s.active();
    Views.statusRow(
        body,
        "Allowlist in use",
        s.prefixes.isEmpty() ? Boolean.FALSE : active ? Boolean.TRUE : null,
        s.prefixes.isEmpty() ? "OFF" : active ? "ON · " + s.prefixes.size() + " prefix(es)" : "Saved, not active");
    if (!s.prefixes.isEmpty() && !active)
      Views.caption(body, "Last result: " + s.status + ". Save again to reapply.");
    boolean lhdc = s.codec.toUpperCase(java.util.Locale.ROOT).startsWith("LHDC");
    Views.statusRow(
        body,
        "Codec in use now",
        s.codec.isEmpty() ? null : lhdc,
        s.codec.isEmpty() ? "Nothing connected" : s.codec);
    Views.caption(body, "Read from Android's Bluetooth service, not from Ember's settings.");

    if (s.moduleBlocks())
      Views.callout(
          body,
          Views.Tone.WARNING,
          "The LHDC Allowlist module is enabled",
          "Ember won't change the list while the separate KernelSU module manages it. Import its"
              + " addresses below, then turn the module off in KernelSU → Modules and save here."
              + " Ember doesn't remove other modules.");
    else if (s.mount.equals("module"))
      Views.callout(
          body,
          Views.Tone.INFO,
          null,
          "The old LHDC module's list is still mounted from before. Saving here replaces it with"
              + " Ember's; no reboot needed.");
    else if (s.mount.equals("other"))
      Views.callout(
          body,
          Views.Tone.WARNING,
          "Another tool's list is mounted",
          "Something other than Ember or the old LHDC module has replaced the Bluetooth interop"
              + " list. Ember won't change it until that tool is turned off and a soft reboot"
              + " clears its mount.");

    if (!s.modulePrefixes.isEmpty() && !draft.containsAll(s.modulePrefixes))
      Views.button(
          Views.actions(body),
          "Import " + s.modulePrefixes.size() + " from the old LHDC module",
          () -> {
            draft.addAll(s.modulePrefixes);
            redraw.run();
          });

    Views.divider(body);
    Views.heading(body, "Paired devices");
    if (s.paired.isEmpty()) Views.caption(body, "No paired Bluetooth devices found.");
    for (LhdcRepository.Device d : s.paired) {
      boolean on = draft.contains(d.prefix);
      Views.statusRow(body, d.name + " · " + d.prefix, on, on ? "LHDC" : "—");
      Views.button(
          Views.actions(body),
          (on ? "Remove " : "Add ") + d.name,
          () -> {
            if (on) draft.remove(d.prefix);
            else draft.add(d.prefix);
            redraw.run();
          });
    }

    Views.heading(body, "Other prefixes");
    Set<String> pairedPrefixes = new HashSet<>();
    for (LhdcRepository.Device d : s.paired) pairedPrefixes.add(d.prefix);
    for (String p : draft)
      if (!pairedPrefixes.contains(p)) {
        Views.statusRow(body, p, true, "LHDC");
        Views.button(
            Views.actions(body),
            "Remove " + p,
            () -> {
              draft.remove(p);
              redraw.run();
            });
      }
    EditText input = new EditText(c);
    input.setHint("First three bytes, e.g. 40:ed:98");
    input.setSingleLine(true);
    input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
    input.setTextColor(Views.color(c, dev.mokomis.oppopilot.core.R.color.op_text));
    input.setHintTextColor(Views.color(c, dev.mokomis.oppopilot.core.R.color.op_text_muted));
    body.addView(input);
    Views.button(
        Views.actions(body),
        "Add prefix",
        () -> {
          try {
            draft.add(LhdcRepository.prefix(input.getText().toString()));
            redraw.run();
          } catch (IllegalArgumentException e) {
            h.message(e.getMessage());
          }
        });

    Views.divider(body);
    LinearLayout actions = Views.actions(body);
    if (changed)
      Views.primaryButton(
          actions,
          draft.isEmpty() ? "Remove allowlist…" : "Save and apply…",
          () ->
              h.confirm(
                  draft.isEmpty() ? "Remove the LHDC allowlist?" : "Apply this LHDC allowlist?",
                  draft.isEmpty()
                      ? "The stock interop list is used again and the startup helper is removed."
                      : "Prefixes: "
                          + String.join(", ", draft)
                          + "\n\nThe list is rebuilt from the stock file and mounted now, and a"
                          + " startup helper reapplies it. Turn Bluetooth off and on afterwards.",
                  draft.isEmpty() ? "Remove" : "Apply",
                  () ->
                      h.task(
                          "Saving LHDC allowlist",
                          () -> repo.save(draft),
                          msg ->
                              h.confirm(
                                  "Restart Bluetooth now?",
                                  "Bluetooth reads the list when it starts. Restarting it now"
                                      + " disconnects your headphones for a few seconds; they"
                                      + " reconnect on their own.",
                                  "Restart",
                                  () -> restart(repo, h, reload)))));
    if (changed)
      Views.button(
          actions,
          "Discard changes",
          () -> {
            draft.clear();
            draft.addAll(s.prefixes);
            redraw.run();
          });
    if (!changed && !s.prefixes.isEmpty())
      Views.button(
          actions,
          "Restart Bluetooth…",
          () ->
              h.confirm(
                  "Restart Bluetooth?",
                  "Turns Bluetooth off and on so it reads the list again, then shows the codec"
                      + " in use. Headphones disconnect for a few seconds.",
                  "Restart",
                  () -> restart(repo, h, reload)));
    if (!changed && (!s.prefixes.isEmpty() || s.helper))
      Views.dangerButton(
          actions,
          "Remove allowlist…",
          () ->
              h.confirm(
                  "Remove the LHDC allowlist?",
                  "The stock interop list is used again and the startup helper is removed. Turn"
                      + " Bluetooth off and on afterwards.",
                  "Remove",
                  () ->
                      h.task(
                          "Removing LHDC allowlist",
                          repo::remove,
                          msg -> {
                            h.message(msg);
                            reload.run();
                          })));
  }

  private static void restart(LhdcRepository repo, FeatureHost h, Runnable reload) {
    h.task(
        "Restarting Bluetooth",
        repo::restartBluetooth,
        msg -> {
          h.message(msg);
          reload.run();
        });
  }
}
