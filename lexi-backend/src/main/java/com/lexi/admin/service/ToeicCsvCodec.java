package com.lexi.admin.service;

import java.util.ArrayList;
import java.util.List;

/**
 * RFC-4180-aware CSV parser & hardened exporter for the TOEIC word list.
 * Supports quoted fields, semicolon/comma/tab delimiters, CRLF/LF newlines,
 * and spreadsheet formula-injection neutralization on export.
 */
public final class ToeicCsvCodec {

  private ToeicCsvCodec() {
  }

  public static List<String> parseLine(String line) {
    char delimiter = detectDelimiter(line);
    List<String> fields = new ArrayList<>();
    StringBuilder current = new StringBuilder();
    boolean inQuotes = false;

    for (int i = 0; i < line.length(); i++) {
      char c = line.charAt(i);
      if (inQuotes) {
        if (c == '"') {
          if (i + 1 < line.length() && line.charAt(i + 1) == '"') {
            current.append('"');
            i++;
          } else {
            inQuotes = false;
          }
        } else {
          current.append(c);
        }
      } else {
        if (c == '"' && current.isEmpty()) {
          inQuotes = true;
        } else if (c == delimiter) {
          fields.add(current.toString().trim());
          current.setLength(0);
        } else {
          current.append(c);
        }
      }
    }
    fields.add(current.toString().trim());
    return fields;
  }

  public static String formatRow(String word, String meaning, String group) {
    return formatCell(word) + ";" + formatCell(meaning) + ";" + formatCell(group);
  }

  public static String formatCell(String value) {
    if (value == null || value.isEmpty()) {
      return "";
    }
    String safe = neutralizeFormula(value);
    boolean needsQuote = safe.indexOf(';') >= 0
        || safe.indexOf('"') >= 0
        || safe.indexOf('\n') >= 0
        || safe.indexOf('\r') >= 0;
    if (!needsQuote) {
      return safe;
    }
    return "\"" + safe.replace("\"", "\"\"") + "\"";
  }

  private static String neutralizeFormula(String value) {
    String strippedLeading = value.stripLeading();
    if (!strippedLeading.isEmpty()) {
      char first = strippedLeading.charAt(0);
      if (first == '=' || first == '+' || first == '-' || first == '@') {
        return "'" + value;
      }
    }
    return value;
  }

  private static char detectDelimiter(String line) {
    boolean inQuotes = false;
    boolean hasComma = false;
    boolean hasTab = false;
    for (int i = 0; i < line.length(); i++) {
      char c = line.charAt(i);
      if (c == '"') {
        inQuotes = !inQuotes;
      } else if (!inQuotes) {
        if (c == ';') {
          return ';';
        }
        if (c == '\t') {
          hasTab = true;
        } else if (c == ',') {
          hasComma = true;
        }
      }
    }
    if (hasTab) {
      return '\t';
    }
    return hasComma ? ',' : ';';
  }
}
