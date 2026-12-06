package com.lexi.quiz.dto;

import java.util.List;

public record QuizClientQuestion(
    int index,
    String term,
    String question,
    List<String> options
) {
}
