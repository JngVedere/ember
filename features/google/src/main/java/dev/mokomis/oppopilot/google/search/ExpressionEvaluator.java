// SPDX-License-Identifier: GPL-3.0-only
package dev.mokomis.oppopilot.google.search;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Locale;

/**
 * Lightweight recursive-descent calculator for Spotlight-style inline arithmetic. Returns null
 * unless the input contains at least one operator and parses completely cleanly.
 */
public final class ExpressionEvaluator {
  private final String src;
  private int pos;
  private boolean sawOperator;

  private ExpressionEvaluator(String src) {
    this.src = src;
  }

  public static String evaluate(String raw) {
    if (raw == null) return null;
    String s =
        raw.replace('×', '*').replace('÷', '/').replace('−', '-').replace(",", "").trim();
    if (s.length() < 3 || s.length() > 80) return null;
    ExpressionEvaluator p = new ExpressionEvaluator(s);
    try {
      double val = p.parseExpr();
      p.skipWs();
      if (p.pos != p.src.length() || !p.sawOperator || Double.isNaN(val) || Double.isInfinite(val))
        return null;
      return format(val);
    } catch (RuntimeException e) {
      return null;
    }
  }

  private static String format(double v) {
    if (Math.abs(v) < 1e15 && Math.abs(v - Math.rint(v)) < 1e-9) {
      return String.format(Locale.US, "%,d", (long) Math.rint(v));
    }
    BigDecimal bd = BigDecimal.valueOf(v).setScale(6, RoundingMode.HALF_UP).stripTrailingZeros();
    return bd.toPlainString();
  }

  private void skipWs() {
    while (pos < src.length() && Character.isWhitespace(src.charAt(pos))) pos++;
  }

  private boolean eat(char c) {
    skipWs();
    if (pos < src.length() && src.charAt(pos) == c) {
      pos++;
      return true;
    }
    return false;
  }

  private double parseExpr() {
    double x = parseTerm();
    for (; ; ) {
      if (eat('+')) {
        sawOperator = true;
        x += parseTerm();
      } else if (eat('-')) {
        sawOperator = true;
        x -= parseTerm();
      } else {
        return x;
      }
    }
  }

  private double parseTerm() {
    double x = parsePower();
    for (; ; ) {
      if (eat('*')) {
        sawOperator = true;
        x *= parsePower();
      } else if (eat('/')) {
        sawOperator = true;
        double d = parsePower();
        if (d == 0.0) throw new ArithmeticException("div0");
        x /= d;
      } else {
        return x;
      }
    }
  }

  private double parsePower() {
    double x = parseUnary();
    if (eat('^')) {
      sawOperator = true;
      x = Math.pow(x, parsePower());
    }
    return x;
  }

  private double parseUnary() {
    if (eat('+')) return parseUnary();
    if (eat('-')) return -parseUnary();
    return parsePrimary();
  }

  private double parsePrimary() {
    skipWs();
    double val;
    if (eat('(')) {
      val = parseExpr();
      if (!eat(')')) throw new IllegalArgumentException("unclosed");
    } else {
      int start = pos;
      boolean dot = false;
      while (pos < src.length()) {
        char c = src.charAt(pos);
        if (c >= '0' && c <= '9') pos++;
        else if (c == '.' && !dot) {
          dot = true;
          pos++;
        } else break;
      }
      if (pos == start) throw new IllegalArgumentException("expected number");
      val = Double.parseDouble(src.substring(start, pos));
    }
    if (eat('%')) {
      sawOperator = true;
      val /= 100.0;
    }
    return val;
  }
}
