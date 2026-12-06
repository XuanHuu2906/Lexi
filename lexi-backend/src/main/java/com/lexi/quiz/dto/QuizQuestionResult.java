package com.lexi.quiz.dto;

public record QuizQuestionResult(
    int index,
    boolean correct,
    int yourAnswer,
    int answerIndex,
    String explanation
) {
}
