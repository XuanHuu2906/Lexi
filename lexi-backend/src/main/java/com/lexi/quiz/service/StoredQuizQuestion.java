package com.lexi.quiz.service;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.List;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record StoredQuizQuestion(
    String term,
    String question,
    List<String> options,
    int answerIndex,
    String explanation,
    Integer userAnswer
) {
  public StoredQuizQuestion withUserAnswer(Integer newUserAnswer) {
    return new StoredQuizQuestion(
        term,
        question,
        options,
        answerIndex,
        explanation,
        newUserAnswer);
  }
}
