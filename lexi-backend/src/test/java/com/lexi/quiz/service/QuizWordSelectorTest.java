package com.lexi.quiz.service;

import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Random;

import static org.assertj.core.api.Assertions.assertThat;

class QuizWordSelectorTest {

  private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 6, 12, 0);

  @Test
  void shouldPrioritizeDueOverdueThenHardestThenNoSrs() {
    var overdueOlder = new QuizWordSelector.PoolWord("w1", "a", "m", false, NOW.minusDays(5), 2.5);
    var overdueNewer = new QuizWordSelector.PoolWord("w2", "b", "m", false, NOW.minusDays(1), 1.3);
    var futureHard = new QuizWordSelector.PoolWord("w3", "c", "m", false, NOW.plusDays(3), 1.4);
    var futureEasy = new QuizWordSelector.PoolWord("w4", "d", "m", false, NOW.plusDays(1), 2.6);
    var noSrs = new QuizWordSelector.PoolWord("w5", "e", "m", false, null, null);

    List<QuizWordSelector.PoolWord> ordered = QuizWordSelector.selectBySrsPriority(
        List.of(noSrs, futureEasy, overdueNewer, futureHard, overdueOlder),
        5,
        NOW);

    assertThat(ordered)
        .extracting(QuizWordSelector.PoolWord::id)
        .containsExactly("w1", "w2", "w3", "w4", "w5");
  }

  @Test
  void shouldResetCycleAndTopUpWithoutRepeatingWordsInSameQuiz() {
    var q1 = new QuizWordSelector.PoolWord("w1", "a", "m", true, NOW.minusDays(2), 2.5);
    var q2 = new QuizWordSelector.PoolWord("w2", "b", "m", true, NOW.minusDays(1), 2.5);
    var q3 = new QuizWordSelector.PoolWord("w3", "c", "m", true, NOW.plusDays(1), 1.5);
    var unq1 = new QuizWordSelector.PoolWord("w4", "d", "m", false, NOW.plusDays(5), 2.5);

    QuizWordSelector.SelectionPlan plan = QuizWordSelector.select(
        List.of(q1, q2, q3, unq1),
        4,
        NOW,
        new Random(42));

    assertThat(plan.cycleReset()).isTrue();
    assertThat(plan.selected())
        .extracting(QuizWordSelector.PoolWord::id)
        .containsExactlyInAnyOrder("w1", "w2", "w3", "w4");
  }

  @Test
  void shouldNotResetCycleWhenEnoughUnquizzedWordsExist() {
    var w1 = new QuizWordSelector.PoolWord("w1", "a", "m", false, NOW.minusDays(1), 2.5);
    var w2 = new QuizWordSelector.PoolWord("w2", "b", "m", false, NOW.minusDays(1), 2.5);
    var w3 = new QuizWordSelector.PoolWord("w3", "c", "m", false, NOW.minusDays(1), 2.5);
    var w4 = new QuizWordSelector.PoolWord("w4", "d", "m", false, NOW.minusDays(1), 2.5);
    var w5 = new QuizWordSelector.PoolWord("w5", "e", "m", true, NOW.minusDays(10), 1.3);

    QuizWordSelector.SelectionPlan plan = QuizWordSelector.select(
        List.of(w1, w2, w3, w4, w5),
        4,
        NOW,
        new Random(7));

    assertThat(plan.cycleReset()).isFalse();
    assertThat(plan.selected())
        .extracting(QuizWordSelector.PoolWord::id)
        .containsExactlyInAnyOrder("w1", "w2", "w3", "w4");
  }
}
