package com.lexi.quiz.dto;

import com.lexi.quiz.domain.QuizStatus;

import java.util.List;

public record QuizDetailResponse(
    String quizId,
    int total,
    int score,
    QuizStatus status,
    List<QuizDetailQuestion> questions
) {
}
