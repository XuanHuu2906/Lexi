package com.lexi.words.dto;

import java.util.List;

public record QuickAddWordResponse(
    WordResponse word,
    boolean isToeicTerm,
    List<QuickAddSynonymResponse> synonyms
) {
}
