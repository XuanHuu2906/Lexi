package com.lexi.words.dto;

import com.lexi.words.ai.DictionaryExample;

import java.util.List;

public record GenerateWordExamplesResponse(
    List<DictionaryExample> generated,
    WordResponse word
) {
}
