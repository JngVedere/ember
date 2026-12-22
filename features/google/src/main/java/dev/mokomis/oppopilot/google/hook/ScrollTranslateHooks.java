// SPDX-License-Identifier: GPL-3.0-only
package dev.mokomis.oppopilot.google.hook;

import android.app.ActivityManager;
import android.view.SurfaceControl;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager.LayoutParams;

/** Circle to Search's "Scroll and translate" inside the Google app. */
final class ScrollTranslateHooks {
  private ScrollTranslateHooks() {}

  private static final String SERVICE =
      "com.google.android.libraries.search.lens.omnientlive.OmnientLiveForegroundService";

  static void install(ClassLoader cl) throws Exception {
    // Google hides the button on devices that don't declare the feature.
    HookEnv.hookContextualSearchFeature(cl, "android.app.ApplicationPackageManager");
    HookEnv.hook(
        cl.loadClass("android.view.WindowManagerImpl")
            .getMethod("addView", View.class, ViewGroup.LayoutParams.class),
        chain -> {
          Object result = chain.proceed();
          if (chain.getArg(1) instanceof LayoutParams p
              && p.type == LayoutParams.TYPE_APPLICATION_OVERLAY
              && p.width == LayoutParams.MATCH_PARENT
              && p.height == LayoutParams.MATCH_PARENT
              && (p.flags & LayoutParams.FLAG_NOT_TOUCHABLE) != 0) {
            View view = (View) chain.getArg(0);
            view.postDelayed(() -> exclude(view, 10), 50); // The surface isn't valid yet.
          }
          return result;
        });
    HookEnv.info("Scroll translation ready");
  }

  /** Google captures the screen to translate it, so keep its own translation out of the capture. */
  @SuppressWarnings("deprecation")
  private static void exclude(View view, int tries) {
    if (!view.isAttachedToWindow()) return;
    try {
      Object root = view.getRootSurfaceControl();
      SurfaceControl surface =
          root == null ? null : (SurfaceControl) root.getClass().getMethod("getSurfaceControl").invoke(root);
      if (surface == null || !surface.isValid()) {
        if (tries > 1) view.postDelayed(() -> exclude(view, tries - 1), 100);
        else HookEnv.info("scroll translation: no valid surface");
        return;
      }
      for (ActivityManager.RunningServiceInfo info :
          view.getContext().getSystemService(ActivityManager.class).getRunningServices(Integer.MAX_VALUE)) {
        if (!info.foreground || !SERVICE.equals(info.service.getClassName())) continue;
        try (SurfaceControl.Transaction tx = new SurfaceControl.Transaction()) {
          tx.getClass()
              .getMethod("setSkipScreenshot", SurfaceControl.class, boolean.class)
              .invoke(tx, surface, true);
          tx.apply();
        }
        HookEnv.info("scroll translation kept out of screen capture");
        return;
      }
    } catch (ReflectiveOperationException | RuntimeException e) {
      HookEnv.error("scroll translation capture exclusion failed", e);
    }
  }
}
