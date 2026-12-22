// SPDX-License-Identifier: GPL-3.0-only
package dev.mokomis.oppopilot;

import dev.mokomis.oppopilot.audio.AudioFeature;
import dev.mokomis.oppopilot.controller.ControllerFeature;
import dev.mokomis.oppopilot.core.Feature;
import dev.mokomis.oppopilot.display.DisplayFeature;
import dev.mokomis.oppopilot.gpu.GpuFeature;
import dev.mokomis.oppopilot.wifi.WifiFeature;
import java.util.*;

/** New features register here; no changes to navigation or the root executor are required. */
public final class FeatureRegistry {
  private FeatureRegistry() {}

  public static List<Feature> all() {
    return Collections.unmodifiableList(
        Arrays.asList(
            new OverviewFeature(),
            new dev.mokomis.oppopilot.updates.UpdatesFeature(),
            new AppsFeature(),
            new WifiFeature(),
            new GpuFeature(),
            new ControllerFeature(),
            new DisplayFeature(),
            new dev.mokomis.oppopilot.stylus.StylusFeature(),
            new AudioFeature(),
            new dev.mokomis.oppopilot.google.GoogleFeature(),
            new dev.mokomis.oppopilot.themestore.ThemeStoreFeature(),
            new dev.mokomis.oppopilot.tools.DeveloperFeature(),
            new RecoveryFeature()));
  }
}
