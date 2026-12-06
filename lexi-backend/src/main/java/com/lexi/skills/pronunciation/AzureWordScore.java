package com.lexi.skills.pronunciation;

public record AzureWordScore(
    String word,
    double accuracy,
    String errorType
) {
}
