package com.lexi.quiz.dto;

import java.util.List;

public record SubmitQuizResponse(
    String quizId,
    int score,
    int total,
    List<QuizQuestionResult> results
) {
}
