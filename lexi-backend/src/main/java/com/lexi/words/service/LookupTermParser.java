package com.lexi.words.service;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Parses a raw lookup box into a clean, deduplicated list of vocabulary terms,
 * matching the NestJS {@code parseLookupTerms} contract (TOEIC option pastes,
 * Vietnamese phrase preservation, and a hard cap of {@value #MAX_LOOKUP_TERMS}).
 */
public final class LookupTermParser {

  public static final int MAX_LOOKUP_TERMS = 8;

  private static final Pattern OPTION_LABEL =
      Pattern.compile("^[(\\[{]?(?:[A-Za-z]|\\d{1,2})[)\\].]?$");

  private static final Pattern OPTION_PREFIX =
      Pattern.compile("^[(\\[{]?(?:[A-Za-z]|\\d{1,2})[)\\].}]\\s*");

  private static final Pattern VIETNAMESE = Pattern.compile(
      "[àáảãạăằắẳẵặâầấẩẫậèéẻẽẹêềếểễệìíỉĩịòóỏõọôồốổỗộơờớởỡợùúủũụưừứửữựỳýỷỹỵđ]",
      Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

  private static final Pattern SEPARATORS = Pattern.compile("[\\n\\r,;|/\\t]+");
  private static final Pattern LEADING_NON_LATIN = Pattern.compile("^[^A-Za-z]+");
  private static final Pattern TRAILING_NON_WORD = Pattern.compile("[^A-Za-z'-]+$");
  private static final Pattern LETTER = Pattern.compile("\\p{L}");

  private LookupTermParser() {
  }

  public static List<String> parse(String raw) {
    if (raw == null || raw.isBlank()) {
      return List.of();
    }

    List<String> terms = new ArrayList<>();
    Set<String> seen = new HashSet<>();

    if (VIETNAMESE.matcher(raw).find()) {
      for (String chunk : SEPARATORS.split(raw)) {
        String phrase = chunk.trim();
        if (letterCount(phrase) < 2) {
          continue;
        }
        if (!push(terms, seen, phrase)) {
          break;
        }
      }
      return terms;
    }

    List<String> tokens = new ArrayList<>();
    for (String chunk : SEPARATORS.split(raw)) {
      String trimmed = chunk.trim();
      if (trimmed.isEmpty()) {
        continue;
      }
      for (String token : trimmed.split("\\s+")) {
        if (!token.isEmpty()) {
          tokens.add(token);
        }
      }
    }

    long markerCount = tokens.stream()
        .filter(t -> OPTION_PREFIX.matcher(t).find())
        .count();

    if (markerCount >= 2) {
      List<String> phrase = new ArrayList<>();
      for (String token : tokens) {
        if (OPTION_PREFIX.matcher(token).find()) {
          if (!flushPhrase(phrase, terms, seen)) {
            return terms;
          }
          String glued = cleanWord(token);
          if (!glued.isEmpty()) {
            phrase.add(glued);
          }
        } else {
          String word = cleanWord(token);
          if (!word.isEmpty()) {
            phrase.add(word);
          }
        }
      }
      flushPhrase(phrase, terms, seen);
      return terms;
    }

    List<String> chunks = new ArrayList<>();
    for (String chunk : SEPARATORS.split(raw)) {
      String trimmed = chunk.trim();
      if (!trimmed.isEmpty()) {
        chunks.add(trimmed);
      }
    }

    List<String> units;
    if (chunks.size() >= 2) {
      units = chunks;
    } else if (!chunks.isEmpty()) {
      units = List.of(chunks.get(0).split("\\s+"));
    } else {
      units = List.of();
    }

    for (String unit : units) {
      if (unit.isEmpty() || OPTION_LABEL.matcher(unit).matches()) {
        continue;
      }
      String term = cleanWord(unit);
      if (letterCount(term) < 2) {
        continue;
      }
      if (!push(terms, seen, term)) {
        break;
      }
    }

    return terms;
  }

  private static boolean flushPhrase(
      List<String> phrase,
      List<String> terms,
      Set<String> seen) {
    String joined = String.join(" ", phrase).trim();
    phrase.clear();
    if (letterCount(joined) < 2) {
      return true;
    }
    return push(terms, seen, joined);
  }

  private static String cleanWord(String token) {
    String stripped = OPTION_PREFIX.matcher(token).replaceFirst("");
    stripped = LEADING_NON_LATIN.matcher(stripped).replaceFirst("");
    stripped = TRAILING_NON_WORD.matcher(stripped).replaceFirst("");
    return stripped.trim();
  }

  private static int letterCount(String chunk) {
    Matcher matcher = LETTER.matcher(chunk);
    int count = 0;
    while (matcher.find()) {
      count++;
    }
    return count;
  }

  private static boolean push(List<String> out, Set<String> seen, String term) {
    String key = term.toLowerCase(Locale.ROOT);
    if (!seen.add(key)) {
      return true;
    }
    out.add(term);
    return out.size() < MAX_LOOKUP_TERMS;
  }
}
