package com.lexi.words.ai;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

import java.util.List;

public record DictionaryResult(
    @NotNull String term,
    @NotNull String partOfSpeech,
    @NotNull String phonetic,
    @NotNull String meaning,
    @NotNull String meaningEn,
    @NotNull List<@Valid DictionaryExample> examples,
    @NotNull List<@NotNull String> synonyms,
    @NotNull List<@NotNull String> antonyms,
    @NotNull String contextNote
) {
}
