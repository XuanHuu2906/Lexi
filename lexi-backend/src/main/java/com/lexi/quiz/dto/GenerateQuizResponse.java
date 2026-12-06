package com.lexi.quiz.dto;

import java.util.List;

public record GenerateQuizResponse(
    String quizId,
    int total,
    List<QuizClientQuestion> questions
) {
}
