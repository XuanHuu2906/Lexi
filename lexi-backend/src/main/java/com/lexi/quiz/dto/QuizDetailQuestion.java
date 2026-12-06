package com.lexi.quiz.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.List;

public record QuizDetailQuestion(
    int index,
    String term,
    String question,
    List<String> options,
    Integer userAnswer,
    @JsonInclude(JsonInclude.Include.NON_NULL)
    Integer answerIndex,
    @JsonInclude(JsonInclude.Include.NON_NULL)
    String explanation
) {
}
