// SPDX-License-Identifier: GPL-3.0-only
package dev.mokomis.oppopilot.themestore;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.*;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Structural DEX anchor resolver for R8-obfuscated {@code com.heytap.themestore} APKs.
 *
 * <p>Every logical target is bound only when its anchor matches <b>exactly one</b> method across
 * all DEX files in the APK (fail-safe: 0 or >1 hits leave that target unresolved). DEX files whose
 * raw bytes contain none of the requested anchor strings are skipped without parsing.
 */
public final class ThemeAnchors {
  private ThemeAnchors() {}

  public static final String USER_INFO_MANAGER_DESC = "Lcom/nearme/themespace/UserInfoManager;";
  public static final String USER_INFO_MANAGER_SRC = "UserInfoManager.kt";
  public static final String EXPIRE_RECEIVER_CLASS =
      "com.nearme.themespace.trial.ThemeTrialExpireReceiver";

  static final String AC_ACCOUNT_INFO_DESC =
      "Lcom/platform/usercenter/account/ams/ipc/AcAccountInfo;";
  static final String DEVICE_UTIL_KT_DESC = "Lcom/nearme/themespace/util/DeviceUtilKt;";
  static final String DESC_INFO_DESC = "Lcom/nearme/themespace/download/model/DescriptionInfo;";
  static final String STRING_DESC = "Ljava/lang/String;";
  static final String CONTEXT_DESC = "Landroid/content/Context;";
  static final String INTENT_DESC = "Landroid/content/Intent;";

  static final String STR_START_TRIAL = "startTrial, localProductInfo = ";
  static final String STR_CHECK_TRIAL = "checkTrial, delayTime = ";
  static final String STR_KEY_INNER_1 = "CoreResourceUtil checkResource , ciphertext == null";
  static final String STR_KEY_INNER_2 =
      "basic theme app do not need checkResource forCore KeyInfo! ";
  static final String STR_KEY_OUTER = "CoreResourceUtil checkResource , ciphertext is null ";
  static final String STR_KEY_ALT_1 =
      "basic theme app do not need checkResourceForCore KeyInfo! ";
  static final String STR_KEY_ALT_2 = "checkTheme exception e = ";
  static final String STR_EXPIRE_RECEIVER = "TrialAlarmManager onReceive, action = ";
  static final String STR_NOT_SIM = "not sim, check locale.";
  static final String STR_NO_ACCT_SIM = "can't get account info, check sim card.";
  static final String STR_IS_US = ", is us: ";
  static final String STR_IS_LOGIN = "isLogin ";
  static final String STR_CN = "CN";
  static final String STR_UPG_CHECK_1 = "check upgrade param can not be null";
  static final String STR_UPG_CHECK_2 = "checkUpgrade for package ";
  static final String STR_UPG_DL_1 = "download upgrade param can not be null";
  static final String STR_UPG_DL_2 = "startDownload for package ";
  static final String STR_UPG_INSTALL_1 = "install upgrade param can not be null";
  static final String STR_UPG_INSTALL_2 = "install package ";
  static final String STR_GP_TAG = "GooglePlayUpdateManager";
  static final String STR_GP_CHECK_1 = "Please initialize first.";
  static final String STR_GP_CHECK_2 = "\u68c0\u67e5\u66f4\u65b0\u5931\u8d25";
  static final String STR_GP_START = "checkForUpdate: activity is null or finish ";

  private static final byte[] B_START_TRIAL = ThemeDex.utf8(STR_START_TRIAL);
  private static final byte[] B_CHECK_TRIAL = ThemeDex.utf8(STR_CHECK_TRIAL);
  private static final byte[] B_KEY_INNER_1 = ThemeDex.utf8(STR_KEY_INNER_1);
  private static final byte[] B_KEY_INNER_2 = ThemeDex.utf8(STR_KEY_INNER_2);
  private static final byte[] B_KEY_OUTER = ThemeDex.utf8(STR_KEY_OUTER);
  private static final byte[] B_KEY_ALT_1 = ThemeDex.utf8(STR_KEY_ALT_1);
  private static final byte[] B_KEY_ALT_2 = ThemeDex.utf8(STR_KEY_ALT_2);
  private static final byte[] B_EXPIRE_RECEIVER = ThemeDex.utf8(STR_EXPIRE_RECEIVER);
  private static final byte[] B_NOT_SIM = ThemeDex.utf8(STR_NOT_SIM);
  private static final byte[] B_USER_INFO_DESC = ThemeDex.utf8(USER_INFO_MANAGER_DESC);
  private static final byte[] B_USER_INFO_SRC = ThemeDex.utf8(USER_INFO_MANAGER_SRC);
  private static final byte[] B_AC_ACCOUNT = ThemeDex.utf8(AC_ACCOUNT_INFO_DESC);
  private static final byte[] B_DEVICE_UTIL = ThemeDex.utf8(DEVICE_UTIL_KT_DESC);
  private static final byte[] B_GET_COUNTRY = ThemeDex.utf8("getCountry");
  private static final byte[] B_EQUALS_IC = ThemeDex.utf8("equalsIgnoreCase");
  private static final byte[] B_CN_LITERAL = ThemeDex.dexLiteralBytes(STR_CN);
  private static final byte[] B_UPG_CHECK_1 = ThemeDex.utf8(STR_UPG_CHECK_1);
  private static final byte[] B_UPG_DL_1 = ThemeDex.utf8(STR_UPG_DL_1);
  private static final byte[] B_UPG_INSTALL_1 = ThemeDex.utf8(STR_UPG_INSTALL_1);
  private static final byte[] B_GP_TAG = ThemeDex.utf8(STR_GP_TAG);

  private static final String[] EMPTY_PARAMS = new String[0];
  private static final String[] ONE_STRING = {STRING_DESC};

  /** Resolved anchors; any target with 0 or >1 hits is {@code null}. */
  public static final class Result {
    public final ThemeDex.MethodRef startTrial;
    public final int startTrialHits;

    public final ThemeDex.MethodRef checkTrial;
    public final int checkTrialHits;

    public final ThemeDex.MethodRef expireReceiver;
    public final int expireReceiverHits;

    /** Inner KeyInfo verification ({@code l()}): checks MD5/productId when ciphertext is present. */
    public final ThemeDex.MethodRef keyCheckInner;

    public final int keyCheckInnerDescIndex;
    public final int keyCheckInnerHits;

    /** Outer KeyInfo wrapper ({@code k()}): returns -52 directly when ciphertext is null. */
    public final ThemeDex.MethodRef keyCheckOuter;

    public final int keyCheckOuterDescIndex;
    public final int keyCheckOuterHits;

    /** Alternate KeyInfo wrapper ({@code m()}): returns -52 directly when ciphertext is null. */
    public final ThemeDex.MethodRef keyCheckAlt;

    public final int keyCheckAltDescIndex;
    public final int keyCheckAltHits;

    public final ThemeDex.MethodRef isChinaUser;
    public final int isChinaUserHits;

    public final ThemeDex.MethodRef getCountry;
    public final int getCountryHits;

    public final ThemeDex.MethodRef isNotChinaUser;
    public final int isNotChinaUserHits;

    public final ThemeDex.MethodRef upgradeCheck;
    public final int upgradeCheckHits;

    public final ThemeDex.MethodRef upgradeDownload;
    public final int upgradeDownloadHits;

    public final ThemeDex.MethodRef upgradeInstall;
    public final int upgradeInstallHits;

    public final ThemeDex.MethodRef playUpdateCheck;
    public final int playUpdateCheckHits;

    public final ThemeDex.MethodRef playUpdateStart;
    public final int playUpdateStartHits;

    public final int dexScanned;
    public final int dexParsed;

    Result(
        ThemeDex.MethodRef startTrial,
        int startTrialHits,
        ThemeDex.MethodRef checkTrial,
        int checkTrialHits,
        ThemeDex.MethodRef expireReceiver,
        int expireReceiverHits,
        ThemeDex.MethodRef keyCheckInner,
        int keyCheckInnerDescIndex,
        int keyCheckInnerHits,
        ThemeDex.MethodRef keyCheckOuter,
        int keyCheckOuterDescIndex,
        int keyCheckOuterHits,
        ThemeDex.MethodRef keyCheckAlt,
        int keyCheckAltDescIndex,
        int keyCheckAltHits,
        ThemeDex.MethodRef isChinaUser,
        int isChinaUserHits,
        ThemeDex.MethodRef getCountry,
        int getCountryHits,
        ThemeDex.MethodRef isNotChinaUser,
        int isNotChinaUserHits,
        ThemeDex.MethodRef upgradeCheck,
        int upgradeCheckHits,
        ThemeDex.MethodRef upgradeDownload,
        int upgradeDownloadHits,
        ThemeDex.MethodRef upgradeInstall,
        int upgradeInstallHits,
        ThemeDex.MethodRef playUpdateCheck,
        int playUpdateCheckHits,
        ThemeDex.MethodRef playUpdateStart,
        int playUpdateStartHits,
        int dexScanned,
        int dexParsed) {
      this.startTrial = startTrial;
      this.startTrialHits = startTrialHits;
      this.checkTrial = checkTrial;
      this.checkTrialHits = checkTrialHits;
      this.expireReceiver = expireReceiver;
      this.expireReceiverHits = expireReceiverHits;
      this.keyCheckInner = keyCheckInner;
      this.keyCheckInnerDescIndex = keyCheckInnerDescIndex;
      this.keyCheckInnerHits = keyCheckInnerHits;
      this.keyCheckOuter = keyCheckOuter;
      this.keyCheckOuterDescIndex = keyCheckOuterDescIndex;
      this.keyCheckOuterHits = keyCheckOuterHits;
      this.keyCheckAlt = keyCheckAlt;
      this.keyCheckAltDescIndex = keyCheckAltDescIndex;
      this.keyCheckAltHits = keyCheckAltHits;
      this.isChinaUser = isChinaUser;
      this.isChinaUserHits = isChinaUserHits;
      this.getCountry = getCountry;
      this.getCountryHits = getCountryHits;
      this.isNotChinaUser = isNotChinaUser;
      this.isNotChinaUserHits = isNotChinaUserHits;
      this.upgradeCheck = upgradeCheck;
      this.upgradeCheckHits = upgradeCheckHits;
      this.upgradeDownload = upgradeDownload;
      this.upgradeDownloadHits = upgradeDownloadHits;
      this.upgradeInstall = upgradeInstall;
      this.upgradeInstallHits = upgradeInstallHits;
      this.playUpdateCheck = playUpdateCheck;
      this.playUpdateCheckHits = playUpdateCheckHits;
      this.playUpdateStart = playUpdateStart;
      this.playUpdateStartHits = playUpdateStartHits;
      this.dexScanned = dexScanned;
      this.dexParsed = dexParsed;
    }
  }

  /** Streams {@code classes*.dex} from an APK one entry at a time so peak memory stays small. */
  public static Result scanApk(
      File apk, boolean needRegion, boolean needLocal, boolean needTrial) throws IOException {
    return scanApk(apk, needRegion, needLocal, needTrial, false);
  }

  /** Streams {@code classes*.dex} from an APK one entry at a time so peak memory stays small. */
  public static Result scanApk(
      File apk, boolean needRegion, boolean needLocal, boolean needTrial, boolean needNoUpdate)
      throws IOException {
    Accumulator acc = new Accumulator();
    try (ZipFile zip = new ZipFile(apk)) {
      Enumeration<? extends ZipEntry> entries = zip.entries();
      while (entries.hasMoreElements()) {
        ZipEntry e = entries.nextElement();
        String name = e.getName();
        if (name.startsWith("classes") && name.endsWith(".dex") && !name.contains("/")) {
          byte[] bytes;
          try (InputStream in = zip.getInputStream(e)) {
            bytes = readAll(in, e.getSize());
          }
          scanDexBytes(bytes, needRegion, needLocal, needTrial, needNoUpdate, acc);
        }
      }
    }
    return acc.finish();
  }

  /** Scans an in-memory sequence of DEX blobs (used by JVM tests). */
  public static Result scan(
      Iterable<byte[]> dexList, boolean needRegion, boolean needLocal, boolean needTrial) {
    return scan(dexList, needRegion, needLocal, needTrial, false);
  }

  /** Scans an in-memory sequence of DEX blobs (used by JVM tests). */
  public static Result scan(
      Iterable<byte[]> dexList,
      boolean needRegion,
      boolean needLocal,
      boolean needTrial,
      boolean needNoUpdate) {
    Accumulator acc = new Accumulator();
    for (byte[] bytes : dexList) {
      scanDexBytes(bytes, needRegion, needLocal, needTrial, needNoUpdate, acc);
    }
    return acc.finish();
  }

  private static void scanDexBytes(
      byte[] bytes,
      boolean needRegion,
      boolean needLocal,
      boolean needTrial,
      boolean needNoUpdate,
      Accumulator acc) {
    acc.dexScanned++;
    if (!needRegion && !needLocal && !needTrial && !needNoUpdate) return;

    boolean maybeStart = needTrial && ThemeDex.containsBytes(bytes, B_START_TRIAL);
    boolean maybeCheck = needTrial && ThemeDex.containsBytes(bytes, B_CHECK_TRIAL);
    boolean maybeExpire = needTrial && ThemeDex.containsBytes(bytes, B_EXPIRE_RECEIVER);
    boolean maybeKeyInner =
        needLocal
            && ThemeDex.containsBytes(bytes, B_KEY_INNER_1)
            && ThemeDex.containsBytes(bytes, B_KEY_INNER_2);
    boolean maybeKeyOuter = needLocal && ThemeDex.containsBytes(bytes, B_KEY_OUTER);
    boolean maybeKeyAlt =
        needLocal
            && ThemeDex.containsBytes(bytes, B_KEY_ALT_1)
            && ThemeDex.containsBytes(bytes, B_KEY_ALT_2);
    boolean maybeUserInfo =
        needRegion
            && (ThemeDex.containsBytes(bytes, B_USER_INFO_DESC)
                || ThemeDex.containsBytes(bytes, B_USER_INFO_SRC))
            && (ThemeDex.containsBytes(bytes, B_NOT_SIM)
                || (ThemeDex.containsBytes(bytes, B_AC_ACCOUNT)
                    && ThemeDex.containsBytes(bytes, B_DEVICE_UTIL)
                    && ThemeDex.containsBytes(bytes, B_GET_COUNTRY)));
    boolean maybeIsNotChina =
        needRegion
            && ThemeDex.containsBytes(bytes, B_AC_ACCOUNT)
            && ThemeDex.containsBytes(bytes, B_GET_COUNTRY)
            && ThemeDex.containsBytes(bytes, B_EQUALS_IC)
            && ThemeDex.containsBytes(bytes, B_CN_LITERAL);
    boolean maybeUpgCheck = needNoUpdate && ThemeDex.containsBytes(bytes, B_UPG_CHECK_1);
    boolean maybeUpgDl = needNoUpdate && ThemeDex.containsBytes(bytes, B_UPG_DL_1);
    boolean maybeUpgInstall = needNoUpdate && ThemeDex.containsBytes(bytes, B_UPG_INSTALL_1);
    boolean maybePlayUpdate = needNoUpdate && ThemeDex.containsBytes(bytes, B_GP_TAG);

    if (!maybeStart
        && !maybeCheck
        && !maybeExpire
        && !maybeKeyInner
        && !maybeKeyOuter
        && !maybeKeyAlt
        && !maybeUserInfo
        && !maybeIsNotChina
        && !maybeUpgCheck
        && !maybeUpgDl
        && !maybeUpgInstall
        && !maybePlayUpdate) {
      return;
    }

    ThemeDex dex = ThemeDex.parse(bytes);
    if (dex == null) return;
    acc.dexParsed++;

    int tidVoid = dex.findTypeId("V");
    int tidInt = dex.findTypeId("I");
    int tidBool = dex.findTypeId("Z");
    int tidString = dex.findTypeId(STRING_DESC);
    int tidContext = dex.findTypeId(CONTEXT_DESC);
    int tidIntent = dex.findTypeId(INTENT_DESC);

    int sidStart = maybeStart ? dex.findStringId(STR_START_TRIAL) : -1;
    int sidCheck = maybeCheck ? dex.findStringId(STR_CHECK_TRIAL) : -1;
    int sidExpire = maybeExpire ? dex.findStringId(STR_EXPIRE_RECEIVER) : -1;
    int sidOnReceive = maybeExpire ? dex.findStringId("onReceive") : -1;
    int sidKeyInner1 = maybeKeyInner ? dex.findStringId(STR_KEY_INNER_1) : -1;
    int sidKeyInner2 = maybeKeyInner ? dex.findStringId(STR_KEY_INNER_2) : -1;
    int sidKeyOuter = maybeKeyOuter ? dex.findStringId(STR_KEY_OUTER) : -1;
    int sidKeyAlt1 = maybeKeyAlt ? dex.findStringId(STR_KEY_ALT_1) : -1;
    int sidKeyAlt2 = maybeKeyAlt ? dex.findStringId(STR_KEY_ALT_2) : -1;

    int tidUserInfo = maybeUserInfo ? dex.findTypeId(USER_INFO_MANAGER_DESC) : -1;
    int sidUserInfoSrc = maybeUserInfo ? dex.findStringId(USER_INFO_MANAGER_SRC) : -1;
    int sidNotSim = maybeUserInfo ? dex.findStringId(STR_NOT_SIM) : -1;
    int sidNoAcctSim = maybeUserInfo ? dex.findStringId(STR_NO_ACCT_SIM) : -1;
    int sidIsUs = maybeUserInfo ? dex.findStringId(STR_IS_US) : -1;
    int sidIsLogin = maybeUserInfo ? dex.findStringId(STR_IS_LOGIN) : -1;

    int midGetCountry =
        (maybeUserInfo || maybeIsNotChina)
            ? dex.findMethodId(AC_ACCOUNT_INFO_DESC, "getCountry", EMPTY_PARAMS, STRING_DESC)
            : -1;
    int[] midsDeviceUtilStr0 =
        maybeUserInfo
            ? dex.findMethodIdsByOwnerAndProto(DEVICE_UTIL_KT_DESC, EMPTY_PARAMS, STRING_DESC)
            : new int[0];

    int sidCn = maybeIsNotChina ? dex.findStringId(STR_CN) : -1;
    int midEqualsIc =
        maybeIsNotChina
            ? dex.findMethodId(STRING_DESC, "equalsIgnoreCase", ONE_STRING, "Z")
            : -1;

    int sidUpgCheck1 = maybeUpgCheck ? dex.findStringId(STR_UPG_CHECK_1) : -1;
    int sidUpgCheck2 = maybeUpgCheck ? dex.findStringId(STR_UPG_CHECK_2) : -1;
    int sidUpgDl1 = maybeUpgDl ? dex.findStringId(STR_UPG_DL_1) : -1;
    int sidUpgDl2 = maybeUpgDl ? dex.findStringId(STR_UPG_DL_2) : -1;
    int sidUpgInstall1 = maybeUpgInstall ? dex.findStringId(STR_UPG_INSTALL_1) : -1;
    int sidUpgInstall2 = maybeUpgInstall ? dex.findStringId(STR_UPG_INSTALL_2) : -1;
    int sidGpTag = maybePlayUpdate ? dex.findStringId(STR_GP_TAG) : -1;
    int sidGpCheck1 = maybePlayUpdate ? dex.findStringId(STR_GP_CHECK_1) : -1;
    int sidGpCheck2 = maybePlayUpdate ? dex.findStringId(STR_GP_CHECK_2) : -1;
    int sidGpStart = maybePlayUpdate ? dex.findStringId(STR_GP_START) : -1;

    boolean doStart = sidStart >= 0 && tidVoid >= 0;
    boolean doCheck = sidCheck >= 0 && tidVoid >= 0;
    boolean doExpire =
        sidExpire >= 0 && sidOnReceive >= 0 && tidVoid >= 0 && tidContext >= 0 && tidIntent >= 0;
    boolean doKeyInner = sidKeyInner1 >= 0 && sidKeyInner2 >= 0 && tidInt >= 0;
    boolean doKeyOuter = sidKeyOuter >= 0 && tidInt >= 0;
    boolean doKeyAlt = sidKeyAlt1 >= 0 && sidKeyAlt2 >= 0 && tidInt >= 0;
    boolean doUserInfo = maybeUserInfo && (tidUserInfo >= 0 || sidUserInfoSrc >= 0);
    boolean doIsNotChina = sidCn >= 0 && midGetCountry >= 0 && midEqualsIc >= 0 && tidBool >= 0;
    boolean doUpgCheck = sidUpgCheck1 >= 0 && sidUpgCheck2 >= 0 && tidVoid >= 0;
    boolean doUpgDl = sidUpgDl1 >= 0 && sidUpgDl2 >= 0 && tidBool >= 0;
    boolean doUpgInstall = sidUpgInstall1 >= 0 && sidUpgInstall2 >= 0 && tidVoid >= 0;
    boolean doGpCheck = sidGpTag >= 0 && sidGpCheck1 >= 0 && sidGpCheck2 >= 0 && tidVoid >= 0;
    boolean doGpStart = sidGpTag >= 0 && sidGpStart >= 0 && tidBool >= 0;

    if (!doStart
        && !doCheck
        && !doExpire
        && !doKeyInner
        && !doKeyOuter
        && !doKeyAlt
        && !doUserInfo
        && !doIsNotChina
        && !doUpgCheck
        && !doUpgDl
        && !doUpgInstall
        && !doGpCheck
        && !doGpStart) {
      return;
    }

    int[] onReceiveParamIds = {tidContext, tidIntent};
    int[] emptyIds = new int[0];

    dex.forEachClass(
        (classTypeIdx, classAccess, srcStrIdx, classDataOff) -> {
          boolean exactUserInfo = doUserInfo && tidUserInfo >= 0 && classTypeIdx == tidUserInfo;
          boolean fallbackUserInfo = false;
          if (doUserInfo && !exactUserInfo && sidUserInfoSrc >= 0 && srcStrIdx == sidUserInfoSrc) {
            String desc = dex.typeAt(classTypeIdx);
            if (desc != null && desc.indexOf('$') < 0) {
              fallbackUserInfo = true;
            }
          }

          if (exactUserInfo) acc.exactUserInfoClasses++;

          List<ThemeDex.MethodRef> fbIsChina = fallbackUserInfo ? new ArrayList<>() : null;
          List<ThemeDex.MethodRef> fbGetCountry = fallbackUserInfo ? new ArrayList<>() : null;
          boolean[] fbHasIsLogin = fallbackUserInfo ? new boolean[1] : null;
          boolean isFallback = fallbackUserInfo;

          dex.forEachMethod(
              classDataOff,
              (mid, access, codeOff) -> {
                int pid = dex.methodProtoIdx(mid);
                int retIdx = dex.protoRetTypeIdx(pid);

                boolean cStart = doStart && retIdx == tidVoid;
                boolean cCheck = doCheck && retIdx == tidVoid;
                boolean cExpire =
                    doExpire
                        && dex.methodNameIdx(mid) == sidOnReceive
                        && dex.protoMatches(pid, onReceiveParamIds, tidVoid);
                boolean cKeyInner = doKeyInner && retIdx == tidInt;
                boolean cKeyOuter = doKeyOuter && retIdx == tidInt;
                boolean cKeyAlt = doKeyAlt && retIdx == tidInt;
                boolean cIsNotChina = doIsNotChina && dex.protoMatches(pid, emptyIds, tidBool);

                boolean cIsChina =
                    (exactUserInfo || isFallback)
                        && sidNotSim >= 0
                        && sidNoAcctSim >= 0
                        && tidBool >= 0
                        && dex.protoMatches(pid, emptyIds, tidBool);
                boolean cGetCountry =
                    (exactUserInfo || isFallback)
                        && midGetCountry >= 0
                        && midsDeviceUtilStr0.length > 0
                        && tidString >= 0
                        && dex.protoMatches(pid, emptyIds, tidString);
                boolean cIsLogin =
                    isFallback
                        && sidIsLogin >= 0
                        && tidBool >= 0
                        && dex.protoMatches(pid, emptyIds, tidBool);
                boolean cUpgCheck = doUpgCheck && retIdx == tidVoid;
                boolean cUpgDl = doUpgDl && retIdx == tidBool;
                boolean cUpgInstall = doUpgInstall && retIdx == tidVoid;
                boolean cGpCheck = doGpCheck && retIdx == tidVoid;
                boolean cGpStart = doGpStart && retIdx == tidBool;

                if (!cStart
                    && !cCheck
                    && !cExpire
                    && !cKeyInner
                    && !cKeyOuter
                    && !cKeyAlt
                    && !cIsNotChina
                    && !cIsChina
                    && !cGetCountry
                    && !cIsLogin
                    && !cUpgCheck
                    && !cUpgDl
                    && !cUpgInstall
                    && !cGpCheck
                    && !cGpStart) {
                  return;
                }

                // Bit flags for strings and invokes observed in this method body.
                int[] flags = {0};
                dex.scanCode(
                    codeOff,
                    new ThemeDex.CodeVisitor() {
                      @Override
                      public void onString(int sid) {
                        if (cStart && sid == sidStart) flags[0] |= 1;
                        if (cCheck && sid == sidCheck) flags[0] |= 2;
                        if (cExpire && sid == sidExpire) flags[0] |= 4;
                        if (cKeyInner && sid == sidKeyInner1) flags[0] |= 8;
                        if (cKeyInner && sid == sidKeyInner2) flags[0] |= 16;
                        if (cKeyOuter && sid == sidKeyOuter) flags[0] |= 32;
                        if (cIsNotChina && sid == sidCn) flags[0] |= 64;
                        if (cIsChina && sid == sidNotSim) flags[0] |= 128;
                        if (cIsChina && sid == sidNoAcctSim) flags[0] |= 256;
                        if (cIsChina && sidIsUs >= 0 && sid == sidIsUs) flags[0] |= 512;
                        if (cIsLogin && sid == sidIsLogin) flags[0] |= 1024;
                        if (cKeyAlt && sid == sidKeyAlt1) flags[0] |= 16384;
                        if (cKeyAlt && sid == sidKeyAlt2) flags[0] |= 32768;
                        if (cUpgCheck && sid == sidUpgCheck1) flags[0] |= (1 << 16);
                        if (cUpgCheck && sid == sidUpgCheck2) flags[0] |= (1 << 17);
                        if (cUpgDl && sid == sidUpgDl1) flags[0] |= (1 << 18);
                        if (cUpgDl && sid == sidUpgDl2) flags[0] |= (1 << 19);
                        if (cUpgInstall && sid == sidUpgInstall1) flags[0] |= (1 << 20);
                        if (cUpgInstall && sid == sidUpgInstall2) flags[0] |= (1 << 21);
                        if ((cGpCheck || cGpStart) && sid == sidGpTag) flags[0] |= (1 << 22);
                        if (cGpCheck && sid == sidGpCheck1) flags[0] |= (1 << 23);
                        if (cGpCheck && sid == sidGpCheck2) flags[0] |= (1 << 24);
                        if (cGpStart && sid == sidGpStart) flags[0] |= (1 << 25);
                      }

                      @Override
                      public void onInvoke(int invokedMid) {
                        if ((cIsNotChina || cGetCountry) && invokedMid == midGetCountry) {
                          flags[0] |= 2048;
                        }
                        if (cIsNotChina && invokedMid == midEqualsIc) {
                          flags[0] |= 4096;
                        }
                        if (cGetCountry && containsInt(midsDeviceUtilStr0, invokedMid)) {
                          flags[0] |= 8192;
                        }
                      }
                    });

                int f = flags[0];
                if (f == 0) return;

                ThemeDex.MethodRef ref = null;
                if (cStart && (f & 1) != 0) {
                  if (ref == null) ref = dex.methodRef(mid);
                  if (ref != null) acc.startTrial.add(ref);
                }
                if (cCheck && (f & 2) != 0) {
                  if (ref == null) ref = dex.methodRef(mid);
                  if (ref != null) acc.checkTrial.add(ref);
                }
                if (cExpire && (f & 4) != 0) {
                  if (ref == null) ref = dex.methodRef(mid);
                  if (ref != null) acc.expireReceiver.add(ref);
                }
                if (cKeyInner && (f & (8 | 16)) == (8 | 16)) {
                  if (ref == null) ref = dex.methodRef(mid);
                  if (ref != null && descInfoParamIndex(ref.params) >= 0) {
                    acc.keyCheckInner.add(ref);
                  }
                }
                if (cKeyOuter && (f & 32) != 0) {
                  if (ref == null) ref = dex.methodRef(mid);
                  if (ref != null && descInfoParamIndex(ref.params) >= 0) {
                    acc.keyCheckOuter.add(ref);
                  }
                }
                if (cKeyAlt && (f & (16384 | 32768)) == (16384 | 32768)) {
                  if (ref == null) ref = dex.methodRef(mid);
                  if (ref != null && descInfoParamIndex(ref.params) >= 0) {
                    acc.keyCheckAlt.add(ref);
                  }
                }
                if (cIsNotChina && (f & (64 | 2048 | 4096)) == (64 | 2048 | 4096)) {
                  if (ref == null) ref = dex.methodRef(mid);
                  if (ref != null) acc.isNotChinaUser.add(ref);
                }
                if (cIsChina && (f & (128 | 256)) == (128 | 256) && (f & 512) == 0) {
                  if (ref == null) ref = dex.methodRef(mid);
                  if (ref != null) {
                    if (exactUserInfo) acc.exactIsChina.add(ref);
                    else fbIsChina.add(ref);
                  }
                }
                if (cGetCountry && (f & (2048 | 8192)) == (2048 | 8192)) {
                  if (ref == null) ref = dex.methodRef(mid);
                  if (ref != null) {
                    if (exactUserInfo) acc.exactGetCountry.add(ref);
                    else fbGetCountry.add(ref);
                  }
                }
                if (cIsLogin && (f & 1024) != 0) {
                  fbHasIsLogin[0] = true;
                }
                if (cUpgCheck && (f & ((1 << 16) | (1 << 17))) == ((1 << 16) | (1 << 17))) {
                  if (ref == null) ref = dex.methodRef(mid);
                  if (ref != null) acc.upgradeCheck.add(ref);
                }
                if (cUpgDl && (f & ((1 << 18) | (1 << 19))) == ((1 << 18) | (1 << 19))) {
                  if (ref == null) ref = dex.methodRef(mid);
                  if (ref != null) acc.upgradeDownload.add(ref);
                }
                if (cUpgInstall && (f & ((1 << 20) | (1 << 21))) == ((1 << 20) | (1 << 21))) {
                  if (ref == null) ref = dex.methodRef(mid);
                  if (ref != null) acc.upgradeInstall.add(ref);
                }
                if (cGpCheck
                    && (f & ((1 << 22) | (1 << 23) | (1 << 24)))
                        == ((1 << 22) | (1 << 23) | (1 << 24))) {
                  if (ref == null) ref = dex.methodRef(mid);
                  if (ref != null) acc.playUpdateCheck.add(ref);
                }
                if (cGpStart && (f & ((1 << 22) | (1 << 25))) == ((1 << 22) | (1 << 25))) {
                  if (ref == null) ref = dex.methodRef(mid);
                  if (ref != null) acc.playUpdateStart.add(ref);
                }
              });

          if (isFallback && fbHasIsLogin[0]) {
            acc.fallbackUserInfoClasses++;
            acc.fallbackIsChina.addAll(fbIsChina);
            acc.fallbackGetCountry.addAll(fbGetCountry);
          }
        });
  }

  /** Finds the unique {@code DescriptionInfo} parameter index, or -1 if missing/ambiguous. */
  public static int descInfoParamIndex(String[] params) {
    int exact = -1;
    int exactCount = 0;
    for (int i = 0; i < params.length; i++) {
      if (DESC_INFO_DESC.equals(params[i])) {
        exact = i;
        exactCount++;
      }
    }
    if (exactCount == 1) return exact;
    if (exactCount > 1) return -1;

    int suffix = -1;
    int suffixCount = 0;
    for (int i = 0; i < params.length; i++) {
      if (params[i].endsWith("/DescriptionInfo;")) {
        suffix = i;
        suffixCount++;
      }
    }
    return suffixCount == 1 ? suffix : -1;
  }

  private static boolean containsInt(int[] arr, int target) {
    for (int v : arr) if (v == target) return true;
    return false;
  }

  private static byte[] readAll(InputStream in, long sizeHint) throws IOException {
    int init = sizeHint > 0 && sizeHint <= (32 << 20) ? (int) sizeHint : (1 << 20);
    ByteArrayOutputStream out = new ByteArrayOutputStream(init);
    byte[] buf = new byte[32768];
    for (int n; (n = in.read(buf)) >= 0; ) out.write(buf, 0, n);
    return out.toByteArray();
  }

  private static final class Accumulator {
    final List<ThemeDex.MethodRef> startTrial = new ArrayList<>();
    final List<ThemeDex.MethodRef> checkTrial = new ArrayList<>();
    final List<ThemeDex.MethodRef> expireReceiver = new ArrayList<>();
    final List<ThemeDex.MethodRef> keyCheckInner = new ArrayList<>();
    final List<ThemeDex.MethodRef> keyCheckOuter = new ArrayList<>();
    final List<ThemeDex.MethodRef> keyCheckAlt = new ArrayList<>();
    final List<ThemeDex.MethodRef> isNotChinaUser = new ArrayList<>();
    final List<ThemeDex.MethodRef> upgradeCheck = new ArrayList<>();
    final List<ThemeDex.MethodRef> upgradeDownload = new ArrayList<>();
    final List<ThemeDex.MethodRef> upgradeInstall = new ArrayList<>();
    final List<ThemeDex.MethodRef> playUpdateCheck = new ArrayList<>();
    final List<ThemeDex.MethodRef> playUpdateStart = new ArrayList<>();

    int exactUserInfoClasses;
    final List<ThemeDex.MethodRef> exactIsChina = new ArrayList<>();
    final List<ThemeDex.MethodRef> exactGetCountry = new ArrayList<>();

    int fallbackUserInfoClasses;
    final List<ThemeDex.MethodRef> fallbackIsChina = new ArrayList<>();
    final List<ThemeDex.MethodRef> fallbackGetCountry = new ArrayList<>();

    int dexScanned;
    int dexParsed;

    Result finish() {
      ThemeDex.MethodRef keyInner = unique(keyCheckInner);
      ThemeDex.MethodRef keyOuter = unique(keyCheckOuter);
      ThemeDex.MethodRef keyAlt = unique(keyCheckAlt);

      List<ThemeDex.MethodRef> isChinaHits;
      List<ThemeDex.MethodRef> getCountryHits;
      if (exactUserInfoClasses == 1) {
        isChinaHits = exactIsChina;
        getCountryHits = exactGetCountry;
      } else if (exactUserInfoClasses == 0 && fallbackUserInfoClasses == 1) {
        isChinaHits = fallbackIsChina;
        getCountryHits = fallbackGetCountry;
      } else {
        isChinaHits = Collections.emptyList();
        getCountryHits = Collections.emptyList();
      }

      return new Result(
          unique(startTrial),
          startTrial.size(),
          unique(checkTrial),
          checkTrial.size(),
          unique(expireReceiver),
          expireReceiver.size(),
          keyInner,
          keyInner == null ? -1 : descInfoParamIndex(keyInner.params),
          keyCheckInner.size(),
          keyOuter,
          keyOuter == null ? -1 : descInfoParamIndex(keyOuter.params),
          keyCheckOuter.size(),
          keyAlt,
          keyAlt == null ? -1 : descInfoParamIndex(keyAlt.params),
          keyCheckAlt.size(),
          unique(isChinaHits),
          isChinaHits.size(),
          unique(getCountryHits),
          getCountryHits.size(),
          unique(isNotChinaUser),
          isNotChinaUser.size(),
          unique(upgradeCheck),
          upgradeCheck.size(),
          unique(upgradeDownload),
          upgradeDownload.size(),
          unique(upgradeInstall),
          upgradeInstall.size(),
          unique(playUpdateCheck),
          playUpdateCheck.size(),
          unique(playUpdateStart),
          playUpdateStart.size(),
          dexScanned,
          dexParsed);
    }

    private static ThemeDex.MethodRef unique(List<ThemeDex.MethodRef> list) {
      return list.size() == 1 ? list.get(0) : null;
    }
  }
}
