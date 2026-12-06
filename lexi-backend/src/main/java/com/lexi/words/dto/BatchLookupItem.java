package com.lexi.words.dto;

import com.lexi.words.ai.DictionaryResult;

public record BatchLookupItem(
    String term,
    DictionaryResult result,
    String error
) {
}
