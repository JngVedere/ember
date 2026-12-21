// SPDX-License-Identifier: GPL-3.0-only
package dev.mokomis.oppopilot.stylus;

import dev.mokomis.oppopilot.core.Shell;
import java.io.IOException;
import java.util.*;
import java.util.regex.*;

/**
 * Pure-JVM editor for ColorOS {@code sys_touch_scene_config.xml}.
 *
 * <p>Ember keeps its own delimited {@code <packages>} block at the end of {@code <device
 * name="default">} (before {@code </device>}) so stock blocks — including {@code com.coloros.note}
 * and ColorOS's 16 built-in third-party stylus apps — are never edited or lost, and turning off the
 * last whitelisted app removes Ember's block cleanly. Because HBP's scene map loads entries in file
 * order, placing Ember's block at the end lets it upgrade even an already-listed third-party app to
 * {@code set_package_type:40960} + {@code pen_sensitive_level:3}.
 */
public final class TouchScenePolicy {
  public static final String STOCK_NOTE_PACKAGE = "com.coloros.note";
  static final String BEGIN_MARKER = "<!-- EMBER_STYLUS_BEGIN -->";
  static final String END_MARKER = "<!-- EMBER_STYLUS_END -->";

  private static final Pattern ITEM_PATTERN =
      Pattern.compile("<item\\s+name=\"([^\"]+)\"\\s*/?>");
  private static final Pattern DEVICE_CLOSE = Pattern.compile("(?i)</device>");

  private final String xml;
  private final String eol;
  private final LinkedHashSet<String> managed;

  public TouchScenePolicy(String xml) throws IOException {
    if (xml == null || !xml.contains("<filter-conf>") || !DEVICE_CLOSE.matcher(xml).find()) {
      throw new IOException("Unrecognized touch scene config XML");
    }
    this.xml = xml;
    this.eol = xml.contains("\r\n") ? "\r\n" : "\n";
    this.managed = parseManaged(xml);
  }

  private static LinkedHashSet<String> parseManaged(String xml) throws IOException {
    LinkedHashSet<String> out = new LinkedHashSet<>();
    int begin = xml.indexOf(BEGIN_MARKER);
    int end = xml.indexOf(END_MARKER);
    if (begin < 0 && end < 0) return out;
    if (begin < 0 || end < 0 || end < begin) {
      throw new IOException("Corrupt Ember stylus block markers in touch scene config");
    }
    String block = xml.substring(begin + BEGIN_MARKER.length(), end);
    Matcher m = ITEM_PATTERN.matcher(block);
    while (m.find()) {
      String pkg = m.group(1).trim();
      if (!pkg.isEmpty() && !STOCK_NOTE_PACKAGE.equals(pkg)) out.add(pkg);
    }
    return out;
  }

  /** Packages managed in Ember's stylus block, in insertion order. */
  public Set<String> managedPackages() {
    return Collections.unmodifiableSet(new LinkedHashSet<>(managed));
  }

  public boolean hasManaged(String pkg) {
    return managed.contains(pkg);
  }

  public boolean hasEmberBlock() {
    return xml.contains(BEGIN_MARKER);
  }

  /** Returns a new XML document with {@code pkg} added to or removed from Ember's stylus block. */
  public String change(String pkg, boolean enabled) throws IOException {
    Shell.packageName(pkg);
    if (STOCK_NOTE_PACKAGE.equals(pkg)) {
      throw new IllegalArgumentException("Stock Notes already uses this profile natively");
    }
    LinkedHashSet<String> next = new LinkedHashSet<>(managed);
    if (enabled) next.add(pkg);
    else next.remove(pkg);

    String stripped = stripEmberBlock(xml);
    if (next.isEmpty()) return stripped;

    String block = renderBlock(next, eol);
    Matcher close = DEVICE_CLOSE.matcher(stripped);
    int lastStart = -1;
    while (close.find()) lastStart = close.start();
    if (lastStart < 0) throw new IOException("Missing </device> closing tag");

    // Preserve indentation before </device>
    int lineStart = stripped.lastIndexOf('\n', Math.max(0, lastStart - 1)) + 1;
    String prefix = stripped.substring(0, lineStart);
    String suffix = stripped.substring(lineStart);
    if (!prefix.endsWith("\n")) prefix += eol;
    return prefix + block + suffix;
  }

  private static String stripEmberBlock(String xml) {
    int begin = xml.indexOf(BEGIN_MARKER);
    if (begin < 0) return xml;
    int end = xml.indexOf(END_MARKER, begin);
    if (end < 0) return xml;
    int lineStart = xml.lastIndexOf('\n', Math.max(0, begin - 1)) + 1;
    int afterEnd = end + END_MARKER.length();
    if (afterEnd < xml.length() && xml.charAt(afterEnd) == '\r') afterEnd++;
    if (afterEnd < xml.length() && xml.charAt(afterEnd) == '\n') afterEnd++;
    return xml.substring(0, lineStart) + xml.substring(afterEnd);
  }

  private static String renderBlock(Set<String> pkgs, String eol) {
    StringBuilder sb = new StringBuilder();
    sb.append("\t\t\t").append(BEGIN_MARKER).append(eol);
    sb.append("\t\t\t<packages>").append(eol);
    sb.append("\t\t\t\t<pkg_list>").append(eol);
    for (String pkg : pkgs) {
      sb.append("\t\t\t\t\t<item name=\"").append(pkg).append("\" />").append(eol);
    }
    sb.append("\t\t\t\t</pkg_list>").append(eol);
    sb.append("\t\t\t\t<default>").append(eol);
    sb.append(
            "\t\t\t\t\t<command name=\"set_package_type\" value=\"mod para_effect"
                + " set_package_type:40960\"/>")
        .append(eol);
    sb.append(
            "\t\t\t\t\t<command name=\"pen_sensitive_level\" value=\"mod para_effect"
                + " pen_sensitive_level:3\"/>")
        .append(eol);
    sb.append("\t\t\t\t</default>").append(eol);
    sb.append("\t\t\t</packages>").append(eol);
    sb.append("\t\t\t").append(END_MARKER).append(eol);
    return sb.toString();
  }
}
