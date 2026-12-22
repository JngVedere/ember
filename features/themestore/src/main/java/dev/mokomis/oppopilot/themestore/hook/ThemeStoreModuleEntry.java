// SPDX-License-Identifier: GPL-3.0-only
package dev.mokomis.oppopilot.themestore.hook;

import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.util.Log;
import dev.mokomis.oppopilot.core.Firmware;
import dev.mokomis.oppopilot.themestore.ThemeAnchors;
import dev.mokomis.oppopilot.themestore.ThemeDex;
import dev.mokomis.oppopilot.themestore.ThemeStoreSettings;
import io.github.libxposed.api.XposedInterface;
import io.github.libxposed.api.XposedModule;
import java.io.File;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;

/**
 * Vector entry point for {@code com.heytap.themestore}.
 *
 * <p>Only switches that are enabled when the Theme Store process starts are scanned and hooked;
 * every hook re-reads its {@code persist.ember.themestore.*} property live on invocation so
 * turning a switch off takes effect immediately and turning it on takes effect when Theme Store
 * restarts. Targets whose structural DEX anchor does not resolve to exactly one method are skipped
 * fail-safe and logged.
 */
public final class ThemeStoreModuleEntry extends XposedModule {
  private static final String TAG = "EmberThemeStore";
  private volatile Method getProperty;

  @Override
  public void onPackageReady(PackageReadyParam param) {
    if (!param.isFirstPackage()) return;
    if (!ThemeStoreSettings.PACKAGE.equals(param.getPackageName())) return;
    if (!supported()) {
      note(Log.INFO, "ThemeStore: unsupported device/firmware, skipped", null);
      return;
    }

    boolean region = on(ThemeStoreSettings.REGION);
    boolean local = on(ThemeStoreSettings.LOCAL);
    boolean trial = on(ThemeStoreSettings.TRIAL);
    if (!region && !local && !trial) {
      note(Log.INFO, "ThemeStore: switches off", null);
      return;
    }

    ApplicationInfo info = param.getApplicationInfo();
    String sourceDir = info == null ? null : info.sourceDir;
    File apk = sourceDir == null ? null : new File(sourceDir);
    if (apk == null || !apk.isFile()) {
      note(Log.ERROR, "ThemeStore: APK path unavailable (" + sourceDir + ")", null);
      return;
    }

    ThemeAnchors.Result found;
    try {
      found = ThemeAnchors.scanApk(apk, region, local, trial);
    } catch (Throwable t) {
      note(Log.ERROR, "ThemeStore: DEX scan failed", t);
      return;
    }

    ClassLoader cl = param.getClassLoader();
    List<String> installed = new ArrayList<>();
    List<String> skipped = new ArrayList<>();

    if (region) {
      installRegionHooks(cl, found, installed, skipped);
    }
    if (local) {
      installLocalHooks(cl, found, installed, skipped);
    }
    if (trial) {
      installTrialHooks(cl, found, installed, skipped);
    }

    String summary =
        "ThemeStore: ready ("
            + installed.size()
            + " hooks: "
            + (installed.isEmpty() ? "none" : String.join(", ", installed))
            + "; dex "
            + found.dexParsed
            + "/"
            + found.dexScanned
            + (skipped.isEmpty() ? "" : "; skipped: " + String.join(", ", skipped))
            + ")";
    note(Log.INFO, summary, null);
  }

  private void installRegionHooks(
      ClassLoader cl, ThemeAnchors.Result found, List<String> installed, List<String> skipped) {
    if (found.isChinaUser != null) {
      if (installMethodHook(
          cl,
          found.isChinaUser,
          chain -> on(ThemeStoreSettings.REGION) ? Boolean.TRUE : chain.proceed())) {
        installed.add("isChinaUser");
      } else {
        skipped.add("isChinaUser(reflect)");
      }
    } else {
      skipped.add("isChinaUser(" + found.isChinaUserHits + ")");
    }

    if (found.getCountry != null) {
      if (installMethodHook(
          cl,
          found.getCountry,
          chain -> on(ThemeStoreSettings.REGION) ? "CN" : chain.proceed())) {
        installed.add("getCountry");
      } else {
        skipped.add("getCountry(reflect)");
      }
    } else {
      skipped.add("getCountry(" + found.getCountryHits + ")");
    }

    if (found.isNotChinaUser != null) {
      if (installMethodHook(
          cl,
          found.isNotChinaUser,
          chain -> on(ThemeStoreSettings.REGION) ? Boolean.FALSE : chain.proceed())) {
        installed.add("isNotChinaUser");
      } else {
        skipped.add("isNotChinaUser(reflect)");
      }
    } else {
      skipped.add("isNotChinaUser(" + found.isNotChinaUserHits + ")");
    }
  }

  private void installLocalHooks(
      ClassLoader cl, ThemeAnchors.Result found, List<String> installed, List<String> skipped) {
    installKeyCheckHook(
        cl,
        "keyCheck(l)",
        found.keyCheckInner,
        found.keyCheckInnerDescIndex,
        found.keyCheckInnerHits,
        installed,
        skipped);
    installKeyCheckHook(
        cl,
        "keyCheck(k)",
        found.keyCheckOuter,
        found.keyCheckOuterDescIndex,
        found.keyCheckOuterHits,
        installed,
        skipped);
    installKeyCheckHook(
        cl,
        "keyCheck(m)",
        found.keyCheckAlt,
        found.keyCheckAltDescIndex,
        found.keyCheckAltHits,
        installed,
        skipped);
  }

  private void installKeyCheckHook(
      ClassLoader cl,
      String label,
      ThemeDex.MethodRef ref,
      int descIdx,
      int hits,
      List<String> installed,
      List<String> skipped) {
    if (ref != null && descIdx >= 0) {
      if (installMethodHook(
          cl,
          ref,
          chain -> {
            Object result = chain.proceed();
            if (!on(ThemeStoreSettings.LOCAL)) return result;
            if (result instanceof Integer
                && ThemeStoreSettings.isLocalKeyBypassCode((Integer) result)
                && chain.getArg(descIdx) != null) {
              return 0;
            }
            return result;
          })) {
        installed.add(label);
      } else {
        skipped.add(label + "(reflect)");
      }
    } else {
      skipped.add(label + "(" + hits + ")");
    }
  }

  private void installTrialHooks(
      ClassLoader cl, ThemeAnchors.Result found, List<String> installed, List<String> skipped) {
    if (found.startTrial != null) {
      if (installMethodHook(
          cl,
          found.startTrial,
          chain -> on(ThemeStoreSettings.TRIAL) ? null : chain.proceed())) {
        installed.add("startTrial");
      } else {
        skipped.add("startTrial(reflect)");
      }
    } else {
      skipped.add("startTrial(" + found.startTrialHits + ")");
    }

    if (found.checkTrial != null) {
      if (installMethodHook(
          cl,
          found.checkTrial,
          chain -> on(ThemeStoreSettings.TRIAL) ? null : chain.proceed())) {
        installed.add("checkTrial");
      } else {
        skipped.add("checkTrial(reflect)");
      }
    } else {
      skipped.add("checkTrial(" + found.checkTrialHits + ")");
    }

    XposedInterface.Hooker expireHooker =
        chain -> {
          if (on(ThemeStoreSettings.TRIAL)) {
            Object arg1 = chain.getArg(1);
            if (arg1 instanceof Intent
                && ThemeStoreSettings.isTrialExpireAction(((Intent) arg1).getAction())) {
              return null;
            }
          }
          return chain.proceed();
        };

    if (found.expireReceiver != null) {
      if (installMethodHook(cl, found.expireReceiver, expireHooker)) {
        installed.add("expireReceiver");
      } else {
        skipped.add("expireReceiver(reflect)");
      }
    } else if (found.expireReceiverHits == 0) {
      try {
        Class<?> cls = cl.loadClass(ThemeAnchors.EXPIRE_RECEIVER_CLASS);
        Method onReceive = cls.getDeclaredMethod("onReceive", Context.class, Intent.class);
        onReceive.setAccessible(true);
        installProtective(onReceive, expireHooker);
        installed.add("expireReceiver(class)");
      } catch (Throwable t) {
        note(Log.ERROR, "ThemeStore: expireReceiver fallback failed", t);
        skipped.add("expireReceiver(0)");
      }
    } else {
      skipped.add("expireReceiver(" + found.expireReceiverHits + ")");
    }
  }

  private boolean installMethodHook(
      ClassLoader cl, ThemeDex.MethodRef ref, XposedInterface.Hooker hooker) {
    try {
      Method m = resolveMethod(cl, ref);
      if (Modifier.isAbstract(m.getModifiers()) || Modifier.isNative(m.getModifiers())) {
        return false;
      }
      installProtective(m, hooker);
      return true;
    } catch (Throwable t) {
      note(Log.ERROR, "ThemeStore: hook failed for " + ref.signature(), t);
      return false;
    }
  }

  private void installProtective(Method m, XposedInterface.Hooker hooker) {
    hook(m).setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE).intercept(hooker);
  }

  private static Method resolveMethod(ClassLoader cl, ThemeDex.MethodRef ref) throws Exception {
    Class<?> cls = resolveClass(cl, ref.owner);
    Class<?>[] params = new Class<?>[ref.params.length];
    for (int i = 0; i < ref.params.length; i++) params[i] = resolveClass(cl, ref.params[i]);
    Method m = cls.getDeclaredMethod(ref.name, params);
    m.setAccessible(true);
    return m;
  }

  private static Class<?> resolveClass(ClassLoader cl, String desc) throws ClassNotFoundException {
    switch (desc) {
      case "V":
        return void.class;
      case "Z":
        return boolean.class;
      case "B":
        return byte.class;
      case "C":
        return char.class;
      case "S":
        return short.class;
      case "I":
        return int.class;
      case "J":
        return long.class;
      case "F":
        return float.class;
      case "D":
        return double.class;
      default:
        if (desc.startsWith("[")) return Class.forName(desc.replace('/', '.'), false, cl);
        if (desc.startsWith("L") && desc.endsWith(";")) {
          return cl.loadClass(desc.substring(1, desc.length() - 1).replace('/', '.'));
        }
        throw new ClassNotFoundException(desc);
    }
  }

  private boolean on(String key) {
    return ThemeStoreSettings.enabled(key, getProp(key));
  }

  @android.annotation.SuppressLint("PrivateApi")
  private String getProp(String key) {
    try {
      Method m = getProperty;
      if (m == null) {
        m =
            Class.forName("android.os.SystemProperties")
                .getMethod("get", String.class, String.class);
        getProperty = m;
      }
      Object v = m.invoke(null, key, "");
      return v == null ? "" : String.valueOf(v);
    } catch (Throwable ignored) {
      return "";
    }
  }

  private void note(int priority, String message, Throwable t) {
    try {
      if (t == null) log(priority, null, message);
      else log(priority, null, message, t);
    } catch (Throwable e) {
      Log.println(
          priority, TAG, t == null ? message : message + "\n" + Log.getStackTraceString(t));
    }
  }

  @android.annotation.SuppressLint("PrivateApi")
  private static boolean supported() {
    String rom = "";
    try {
      rom =
          String.valueOf(
              Class.forName("android.os.SystemProperties")
                  .getMethod("get", String.class)
                  .invoke(null, "ro.build.version.oplusrom"));
    } catch (Throwable ignored) {
    }
    return Firmware.MODEL.equals(android.os.Build.MODEL)
        && Firmware.supported(android.os.Build.VERSION.SDK_INT, rom);
  }
}
