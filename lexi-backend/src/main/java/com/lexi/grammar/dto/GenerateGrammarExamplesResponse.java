package com.lexi.grammar.dto;

import java.util.List;

public record GenerateGrammarExamplesResponse(
    List<String> generated,
    GrammarResponse rule
) {
}
