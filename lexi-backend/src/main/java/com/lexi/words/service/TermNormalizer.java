package com.lexi.words.service;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Normalizes a surface word into the TOEIC lookup key: strips parentheticals,
 * trims, and lowercases (e.g. "assurance (n, v)" -> "assurance").
 */
public final class TermNormalizer {

  private static final Pattern PARENTHETICAL = Pattern.compile("\\(.*?\\)");

  private TermNormalizer() {
  }

  public static String normalize(String word) {
    if (word == null) {
      return "";
    }
    return PARENTHETICAL.matcher(word).replaceAll("").trim().toLowerCase(Locale.ROOT);
  }
}
