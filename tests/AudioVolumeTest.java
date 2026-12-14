package dev.mokomis.oppopilot.audio;

import dev.mokomis.oppopilot.core.*;
import java.util.*;

/**
 * The system_server audio settings: the values the hooks would act on (granular steps and the
 * Volume-Up suppressor), refusal before root, parsing of root output including the hook-ready log,
 * and that every generated root script parses.
 */
public final class AudioVolumeTest {
  static void check(boolean value, String what) {
    if (!value) throw new AssertionError(what);
  }

  /** A root executor that only syntax-checks each script with `sh -n`. */
  static RootExecutor syntaxOnly() {
    return new RootExecutor(
        () -> {
          ProcessBuilder pb = new ProcessBuilder("sh", "-n");
          pb.redirectErrorStream(true);
          return pb.start();
        });
  }

  public static void main(String[] args) throws Exception {
    // Hooks never act on a value Ember didn't write: unset, garbage or out of range is default (off).
    check(AudioSettings.value(AudioSettings.STEPS, null) == 0, "steps default off");
    check(AudioSettings.value(AudioSettings.STEPS, "") == 0, "empty steps off");
    check(AudioSettings.value(AudioSettings.STEPS, "100") == 100, "steps in range");
    check(AudioSettings.value(AudioSettings.STEPS, "5") == 0, "steps below range is off");
    check(AudioSettings.value(AudioSettings.STEPS, "9999") == 0, "steps above range is off");
    check(AudioSettings.value(AudioSettings.STEPS, "100;reboot") == 0, "malformed steps off");
    check(AudioSettings.value(AudioSettings.VOLUP, "1") == 1, "volup on");
    check(AudioSettings.value(AudioSettings.VOLUP, "0") == 0, "volup off");
    check(AudioSettings.value(AudioSettings.VOLUP, "2") == 0, "volup only 0/1");
    check(AudioSettings.value(AudioSettings.VOLUP, null) == 0, "volup default off");

    // Validation is strict before any shell interpolation.
    check(AudioSettings.valid(AudioSettings.STEPS, 0), "0 steps valid (off)");
    check(AudioSettings.valid(AudioSettings.STEPS, AudioSettings.GRANULAR_STEPS), "100 valid");
    check(!AudioSettings.valid(AudioSettings.STEPS, 1), "1 step invalid");
    check(!AudioSettings.valid(AudioSettings.VOLUP, 2), "volup 2 invalid");
    refused(() -> AudioSettings.check(AudioSettings.VOLUP, 2), "volup 2");
    refused(() -> AudioSettings.check("persist.ember.audio.x; reboot", 1), "unknown key");

    // getprop parsing picks up only Ember's audio properties.
    Map<String, String> raw =
        AudioSettings.parseGetprop(
            "[persist.ember.audio.steps]: [100]\n"
                + "[persist.ember.audio.volup]: [1]\n"
                + "[persist.ember.google.cts]: [1]\n"
                + "[ro.product.model]: [OPD2515]\n");
    check(raw.size() == 2, "only two audio props parsed");
    check("100".equals(raw.get(AudioSettings.STEPS)), "steps parsed");
    check("1".equals(raw.get(AudioSettings.VOLUP)), "volup parsed");

    // read() parsing: values plus the hook-ready count.
    VolumeRepository.State ready =
        VolumeRepository.parse("@@props\n[persist.ember.audio.volup]: [1]\n@@log\n2\n");
    check(ready.volup == 1 && ready.volumeUpDisabled(), "volup read on");
    check(!ready.granular(), "granular off when unset");
    check(ready.hooksKnown && ready.hooksReady, "hooks ready from log count");

    VolumeRepository.State notReady =
        VolumeRepository.parse("@@props\n[persist.ember.audio.steps]: [100]\n@@log\n0\n");
    check(notReady.granular() && notReady.steps == 100, "granular read on");
    check(notReady.hooksKnown && !notReady.hooksReady, "hooks known but not ready");

    VolumeRepository.State noVector = VolumeRepository.parse("@@props\n@@log\n");
    check(!noVector.hooksKnown, "hooks unknown when log empty");
    check(noVector.steps == 0 && noVector.volup == 0, "defaults when nothing set");

    // Every generated root script parses (set via the public helpers).
    VolumeRepository repo = new VolumeRepository(syntaxOnly());
    check(repo.setGranular(true).equals("Saved."), "granular on script parses");
    check(repo.setGranular(false).equals("Saved."), "granular off script parses");
    check(repo.setVolumeUpDisabled(true).equals("Saved."), "volup on script parses");
    check(repo.setVolumeUpDisabled(false).equals("Saved."), "volup off script parses");

    System.out.println("AudioVolumeTest OK");
  }

  static void refused(Runnable r, String what) {
    try {
      r.run();
    } catch (IllegalArgumentException expected) {
      return;
    }
    throw new AssertionError("not refused: " + what);
  }
}
