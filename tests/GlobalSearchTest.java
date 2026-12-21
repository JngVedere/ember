package dev.mokomis.oppopilot.google;

import dev.mokomis.oppopilot.core.*;
import dev.mokomis.oppopilot.google.search.ExpressionEvaluator;
import dev.mokomis.oppopilot.google.search.KoreanMatcher;

public final class GlobalSearchTest {
  public static void main(String[] args) throws Exception {
    // 1. Validation: reject self-redirect and shell-injection package names before touching root.
    GlobalSearchRepository neverRoot =
        new GlobalSearchRepository(
            new RootExecutor(
                () -> {
                  throw new AssertionError("root must not run on invalid package");
                }));
    for (String bad :
        new String[] {
          "com.heytap.quicksearchbox", "com.evil; reboot", "not_a_pkg", "../etc/passwd"
        }) {
      try {
        neverRoot.setTarget(bad);
        throw new AssertionError("accepted invalid target: " + bad);
      } catch (IllegalArgumentException expected) {
      }
    }

    // 2. Intent matching rules (ColorOS Global Search, Dock Search, gs://, settings exclusion).
    check(
        GlobalSearchSettings.isGlobalSearchIntent(
            "android.search.action.GLOBAL_SEARCH", null, null, null, null),
        "GLOBAL_SEARCH action");
    check(
        GlobalSearchSettings.isGlobalSearchIntent(
            "android.search.action.DOCK_SEARCH", null, null, null, null),
        "DOCK_SEARCH action");
    check(
        GlobalSearchSettings.isGlobalSearchIntent(
            "android.intent.action.VIEW", null, null, null, "gs"),
        "gs:// scheme");
    check(
        GlobalSearchSettings.isGlobalSearchIntent(
            "android.intent.action.MAIN", "com.heytap.quicksearchbox", null, null, null),
        "explicit stock package");
    check(
        !GlobalSearchSettings.isGlobalSearchIntent(
            "android.intent.action.VIEW",
            "com.heytap.quicksearchbox",
            "com.heytap.quicksearchbox",
            "com.heytap.quicksearchbox.ui.activity.DesktopSearchbarSettingsActivity",
            "gs"),
        "searchbar settings excluded");
    check(
        !GlobalSearchSettings.isGlobalSearchIntent(
            "android.intent.action.MAIN", "com.netflix.mediaclient", null, null, null),
        "normal app untouched");

    // 3. Shell syntax (`sh -n`) for read and setTarget.
    GlobalSearchRepository syntax =
        new GlobalSearchRepository(
            new RootExecutor(
                () -> new ProcessBuilder("sh", "-n").redirectErrorStream(true).start()));
    syntax.setTarget("");
    syntax.setTarget(GlobalSearchSettings.BUILTIN_PKG);
    syntax.read();

    // 4. Status parsing.
    GlobalSearchRepository.Status st =
        GlobalSearchRepository.parse(
            "@@prop\ndev.mokomis.oppopilot\n"
                + "@@installed\ndev.mokomis.oppopilot\ncom.google.android.googlequicksearchbox\n"
                + "@@log\n[ I/VectorContext ] dev.mokomis.oppopilot: Google: Global search hooks installed (8)\n");
    check(st.enabled(), "enabled");
    check(GlobalSearchSettings.BUILTIN_PKG.equals(st.targetPkg), "target");
    check(st.installedCandidates.contains(GlobalSearchSettings.BUILTIN_PKG), "installed");
    check(st.hookLogged, "hookLogged");

    // 5. Built-in Quick Search Korean Choseong matcher and calculator.
    check(KoreanMatcher.score("ㄴㅍ", "넷플릭스", "com.netflix.mediaclient") > 0, "choseong netflix");
    check(KoreanMatcher.score("ㅇㅌㅂ", "유튜브", "com.google.android.youtube") > 0, "choseong youtube");
    check(KoreanMatcher.score("net", "Netflix", "com.netflix.mediaclient") > 0, "english prefix");
    check(KoreanMatcher.score("ㅋㅌ", "Netflix", "com.netflix.mediaclient") == 0, "non-match");
    check("408".equals(ExpressionEvaluator.evaluate("12*34")), "calc multiply");
    check("7.5".equals(ExpressionEvaluator.evaluate("(10+5)/2")), "calc parens");
    check("2,200".equals(ExpressionEvaluator.evaluate("2000*1.1")), "calc thousands");
    check("0.3".equals(ExpressionEvaluator.evaluate("0.1+0.2")), "calc float noise");
    check(ExpressionEvaluator.evaluate("12345") == null, "plain number ignored");
    check(ExpressionEvaluator.evaluate("hello") == null, "text ignored");

    System.out.println(
        "PASS: GlobalSearchSettings, intent matcher, shell syntax, status parse, KoreanMatcher & ExpressionEvaluator");
  }

  private static void check(boolean cond, String msg) {
    if (!cond) throw new AssertionError(msg);
  }
}
