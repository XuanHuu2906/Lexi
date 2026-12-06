package com.lexi.skills.pronunciation;

import java.util.List;

public record AzureAssessment(
    double accuracy,
    double fluency,
    double completeness,
    double pronunciation,
    String transcript,
    List<AzureWordScore> words
) {
}
