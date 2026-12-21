// SPDX-License-Identifier: GPL-3.0-only
package dev.mokomis.oppopilot.google.search;

import android.provider.Settings;
import java.util.*;

/** Curated bilingual (Korean + English) Android Settings shortcuts for instant jumping. */
final class SettingsShortcuts {
  private SettingsShortcuts() {}

  static final class Entry {
    final String title;
    final String keywords;
    final String action;

    Entry(String title, String keywords, String action) {
      this.title = title;
      this.keywords = keywords;
      this.action = action;
    }
  }

  static final List<Entry> ALL =
      Collections.unmodifiableList(
          Arrays.asList(
              new Entry("Wi-Fi 설정", "wifi 와이파이 무선 네트워크", Settings.ACTION_WIFI_SETTINGS),
              new Entry("블루투스 설정", "bluetooth bt 블루투스 이어폰", Settings.ACTION_BLUETOOTH_SETTINGS),
              new Entry("디스플레이 설정", "display screen brightness 디스플레이 화면 밝기 주사율", Settings.ACTION_DISPLAY_SETTINGS),
              new Entry("소리 및 진동", "sound volume audio 소리 음량 볼륨 진동", Settings.ACTION_SOUND_SETTINGS),
              new Entry("배터리", "battery power 배터리 전력", Settings.ACTION_BATTERY_SAVER_SETTINGS),
              new Entry("앱 관리", "apps applications packages 앱 관리 어플", Settings.ACTION_APPLICATION_SETTINGS),
              new Entry("저장공간", "storage disk space 저장공간 용량", Settings.ACTION_INTERNAL_STORAGE_SETTINGS),
              new Entry("언어 및 입력", "language locale keyboard 언어 키보드", Settings.ACTION_LOCALE_SETTINGS),
              new Entry("개발자 옵션", "developer options adb usb debugging 개발자 옵션 디버깅", Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS),
              new Entry("보안 및 개인정보", "security lock fingerprint 보안 잠금 지문", Settings.ACTION_SECURITY_SETTINGS),
              new Entry("접근성", "accessibility 접근성", Settings.ACTION_ACCESSIBILITY_SETTINGS),
              new Entry("날짜 및 시간", "date time clock 날짜 시간", Settings.ACTION_DATE_SETTINGS),
              new Entry("기본 앱", "default apps home launcher browser 기본 앱 런처 브라우저", Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)));

  static List<Entry> search(String query) {
    List<int[]> scored = new ArrayList<>();
    for (int i = 0; i < ALL.size(); i++) {
      Entry e = ALL.get(i);
      int s = KoreanMatcher.score(query, e.title, e.keywords);
      if (s > 0) scored.add(new int[] {i, s});
    }
    scored.sort((a, b) -> Integer.compare(b[1], a[1]));
    List<Entry> out = new ArrayList<>();
    for (int i = 0; i < Math.min(3, scored.size()); i++) out.add(ALL.get(scored.get(i)[0]));
    return out;
  }
}
