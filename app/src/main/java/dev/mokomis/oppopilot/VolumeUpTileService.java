// SPDX-License-Identifier: GPL-3.0-only
package dev.mokomis.oppopilot;

import android.graphics.drawable.Icon;
import android.os.Handler;
import android.os.Looper;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;
import android.widget.Toast;
import dev.mokomis.oppopilot.audio.AudioSettings;
import dev.mokomis.oppopilot.audio.VolumeRepository;
import dev.mokomis.oppopilot.core.RootExecutor;
import java.lang.reflect.Method;

/**
 * Quick-settings tile for the "Disable Volume-Up key" audio setting. It reflects and flips the same
 * {@code persist.ember.audio.volup} property the Audio page writes; the system_server hook reads it
 * live. Reading the state is a cheap property read; the flip needs root, so it runs off the main
 * thread and the tile reflects the real value read back afterwards. The key only actually stops once
 * Ember's audio hook has loaded (shown on the Audio page); the tile just records the choice.
 */
public final class VolumeUpTileService extends TileService {
  private final Handler main = new Handler(Looper.getMainLooper());
  private volatile boolean busy;

  @Override
  public void onStartListening() {
    render(disabledNow(), false);
  }

  @Override
  public void onClick() {
    if (busy) return;
    busy = true;
    boolean target = !disabledNow();
    render(target, true); // optimistic, shown as unavailable while applying
    new Thread(
            () -> {
              boolean result = target;
              String error = null;
              try {
                new VolumeRepository(new RootExecutor()).setVolumeUpDisabled(target);
              } catch (Exception e) {
                error = e.getMessage();
                result = disabledNow();
              }
              final boolean r = result;
              final String err = error;
              main.post(
                  () -> {
                    busy = false;
                    render(r, false);
                    if (err != null)
                      Toast.makeText(
                              getApplicationContext(),
                              "Ember couldn't change the Volume-Up setting: " + err,
                              Toast.LENGTH_LONG)
                          .show();
                  });
            },
            "ember-qs-volup")
        .start();
  }

  private void render(boolean disabled, boolean applying) {
    Tile tile = getQsTile();
    if (tile == null) return;
    tile.setLabel("Vol-Up off");
    tile.setIcon(Icon.createWithResource(this, R.drawable.ic_qs_volup));
    tile.setState(
        applying
            ? Tile.STATE_UNAVAILABLE
            : disabled ? Tile.STATE_ACTIVE : Tile.STATE_INACTIVE);
    tile.setContentDescription(
        disabled ? "Volume-Up key disabled by Ember" : "Volume-Up key enabled");
    try {
      tile.setSubtitle(applying ? "Applying…" : disabled ? "Disabled" : "Enabled");
    } catch (NoSuchMethodError ignored) {
      // setSubtitle is API 29+, below the app's minSdk, but guard anyway.
    }
    tile.updateTile();
  }

  /** Best-effort read of the property without root; unreadable or unset reads as "not disabled". */
  private static boolean disabledNow() {
    String raw = "";
    try {
      Method get = Class.forName("android.os.SystemProperties").getMethod("get", String.class);
      raw = String.valueOf(get.invoke(null, AudioSettings.VOLUP));
    } catch (Throwable ignored) {
    }
    return AudioSettings.value(AudioSettings.VOLUP, raw) == 1;
  }
}
