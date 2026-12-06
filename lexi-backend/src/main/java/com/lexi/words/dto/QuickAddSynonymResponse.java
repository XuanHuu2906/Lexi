package com.lexi.words.dto;

public record QuickAddSynonymResponse(
    String word,
    String meaning,
    boolean isToeic
) {
}
