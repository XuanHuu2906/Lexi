package com.lexi.words.service;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class LookupTermParserTest {

  @Test
  void shouldParseToeicOptionPastesKeepingMultiWordPhrasesTogether() {
    List<String> terms = LookupTermParser.parse(
        "(A) far from (B) as for (C) up to (D) in spite of");

    assertThat(terms).containsExactly("far from", "as for", "up to", "in spite of");
  }

  @Test
  void shouldStripGluedOptionMarkersAndDeduplicateCaseInsensitively() {
    List<String> terms = LookupTermParser.parse(
        "(A)infinitely (B)sincerely (C)Infinitely (D)greatly");

    assertThat(terms).containsExactly("infinitely", "sincerely", "greatly");
  }

  @Test
  void shouldPreserveVietnameseMultiSyllablePhrases() {
    List<String> terms = LookupTermParser.parse("đàm phán, kiên cường; hợp đồng");

    assertThat(terms).containsExactly("đàm phán", "kiên cường", "hợp đồng");
  }

  @Test
  void shouldEnforceHardCapOfEightTerms() {
    List<String> terms = LookupTermParser.parse(
        "one two three four five six seven eight nine ten");

    assertThat(terms).hasSize(LookupTermParser.MAX_LOOKUP_TERMS);
    assertThat(terms).containsExactly("one", "two", "three", "four", "five", "six", "seven", "eight");
  }

  @Test
  void shouldReturnEmptyListForJunkOrBlankInput() {
    assertThat(LookupTermParser.parse("   ")).isEmpty();
    assertThat(LookupTermParser.parse("(A) (B) 1. !")).isEmpty();
  }

  @Test
  void shouldNormalizeTermStrippingParentheticals() {
    assertThat(TermNormalizer.normalize("  Assurance (n, v)  ")).isEqualTo("assurance");
    assertThat(TermNormalizer.normalize(null)).isEmpty();
  }
}
