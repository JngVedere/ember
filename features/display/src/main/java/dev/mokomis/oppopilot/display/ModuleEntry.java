// SPDX-License-Identifier: GPL-3.0-only
package dev.mokomis.oppopilot.display;

import android.util.Log;
import dev.mokomis.oppopilot.core.Firmware;
import io.github.libxposed.api.XposedInterface;
import io.github.libxposed.api.XposedModule;
import java.lang.reflect.Method;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Device- and firmware-specific refresh policy hook for OPD2515 on ColorOS 17. */
public final class ModuleEntry extends XposedModule {
  private static final String TAG = "OppoPilotRefresh";
  private static final String POLICY_CLASS =
      "com.android.server.wm.OplusRefreshRatePolicyImpl$PickRefreshRateData";
  private static final Pattern PACKAGE_PATTERN =
      Pattern.compile(
          "(?<![A-Za-z0-9_])([A-Za-z][A-Za-z0-9_]*(?:\\.[A-Za-z0-9_]+){1,})(?![A-Za-z0-9_])");
  private boolean installed;
  private Method getIntProperty;

  @Override
  public void onModuleLoaded(ModuleLoadedParam param) {
    note(
        Log.INFO,
        "Module loaded: system=" + param.isSystemServer() + " process=" + param.getProcessName(),
        null);
    if (!param.isSystemServer()) return;
    // Some Vector boot paths load modules after the system-server lifecycle event.
    // The process context loader is the existing services loader, not a new copy.
    installHook(Thread.currentThread().getContextClassLoader());
  }

  @Override
  public void onSystemServerStarting(SystemServerStartingParam param) {
    installHook(param.getClassLoader());
  }

  @Override
  public void onPackageReady(PackageReadyParam param) {
    if (!param.isFirstPackage()) return;
    if (!NetflixHdrSettings.NETFLIX_PACKAGE.equals(param.getPackageName())) return;
    if (!Firmware.MODEL.equals(android.os.Build.MODEL)
        || !Firmware.supported(android.os.Build.VERSION.SDK_INT, colorOs())) {
      note(Log.INFO, "Unsupported device; Netflix HDR spoof skipped", null);
      return;
    }
    String raw = systemProperty(NetflixHdrSettings.PROP);
    NetflixHdrSettings.Profile profile = NetflixHdrSettings.profileFor(raw);
    if (profile == null) {
      note(Log.INFO, "Netflix HDR spoof off", null);
      return;
    }
    NetflixSpoof.install(
        this,
        param.getClassLoader(),
        profile,
        new NetflixSpoof.Logger() {
          @Override
          public void info(String message) {
            note(Log.INFO, message, null);
          }

          @Override
          public void error(String message, Throwable t) {
            note(Log.ERROR, message, t);
          }
        });
  }

  private synchronized void installHook(ClassLoader loader) {
    note(
        Log.INFO,
        "Hook setup: loader="
            + (loader == null ? "none" : loader.getClass().getSimpleName())
            + " installed="
            + installed,
        null);
    if (installed) return;
    if (!Firmware.MODEL.equals(android.os.Build.MODEL)
        || !Firmware.supported(android.os.Build.VERSION.SDK_INT, colorOs())) {
      note(Log.INFO, "Unsupported device; no refresh hook installed", null);
      return;
    }
    XposedInterface.HookHandle reviseHandle = null, pickHandle = null;
    try {
      Class<?> systemProperties = Class.forName("android.os.SystemProperties");
      getIntProperty = systemProperties.getDeclaredMethod("getInt", String.class, int.class);
      getIntProperty.setAccessible(true);

      Class<?> policy = Class.forName(POLICY_CLASS, false, loader);
      Method revise =
          policy.getDeclaredMethod(
              "reviseWinPreferredIdIfNeeded", int.class, int.class, String.class);
      revise.setAccessible(true);
      Method candidatePackage = policy.getDeclaredMethod("candidateWinPkgName");
      candidatePackage.setAccessible(true);
      Method pick = policy.getDeclaredMethod("getPickPreferredId");
      pick.setAccessible(true);
      reviseHandle =
          hook(revise)
              .setPriority(XposedInterface.PRIORITY_HIGHEST)
              .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
              .intercept(
                  chain -> {
                    int configuredMode = configuredMode((String) chain.getArg(2));
                    if (configuredMode == 2 || configuredMode == 3 || configuredMode == 4) {
                      return configuredMode;
                    }
                    return chain.proceed();
                  });
      pickHandle =
          hook(pick)
              .setPriority(XposedInterface.PRIORITY_HIGHEST)
              .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
              .intercept(
                  chain -> {
                    Object original = chain.proceed();
                    String packageName = (String) candidatePackage.invoke(chain.getThisObject());
                    int mode = configuredMode(packageName);
                    if (mode == 2 || mode == 3 || mode == 4) return mode;
                    return original;
                  });
      installed = true;
      note(Log.INFO, "Per-app refresh policy hook installed", null);
    } catch (Throwable t) {
      if (pickHandle != null)
        try {
          pickHandle.unhook();
        } catch (Throwable ignored) {
        }
      if (reviseHandle != null)
        try {
          reviseHandle.unhook();
        } catch (Throwable ignored) {
        }
      getIntProperty = null;
      note(Log.ERROR, "Unable to install refresh policy hook", t);
    }
  }

  /** ColorOS version string, checked with the same rule as the setup checklist and Shell. */
  private static String colorOs() {
    return systemProperty("ro.build.version.oplusrom");
  }

  private static String systemProperty(String key) {
    try {
      Object val =
          Class.forName("android.os.SystemProperties")
              .getMethod("get", String.class)
              .invoke(null, key);
      return val == null ? "" : String.valueOf(val);
    } catch (Throwable t) {
      return "";
    }
  }

  /**
   * Logs through Vector, which writes to logcat and to its own module log; that log outlives
   * logcat's small boot-time buffer. Vector's daemon only keeps a few tags; a null tag makes Vector
   * log as VectorContext, one of them, with the module name in front of the message. Falls back to
   * logcat alone under a framework that rejects the call.
   */
  private void note(int priority, String message, Throwable t) {
    try {
      if (t == null) log(priority, null, message);
      else log(priority, null, message, t);
    } catch (Throwable e) {
      Log.println(
          priority, TAG, t == null ? message : message + "\n" + Log.getStackTraceString(t));
    }
  }

  private int configuredMode(String reason) {
    if (reason == null || getIntProperty == null) return 0;
    Matcher matcher = PACKAGE_PATTERN.matcher(reason);
    while (matcher.find()) {
      try {
        int mode =
            (Integer) getIntProperty.invoke(null, RefreshRuleKey.propertyFor(matcher.group(1)), 0);
        if (mode == 2 || mode == 3 || mode == 4) return mode;
      } catch (Throwable ignored) {
        return 0;
      }
    }
    return 0;
  }
}
