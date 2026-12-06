package com.lexi.quiz.service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

/**
 * Pure SRS-priority + cycle rotation word selector for quiz generation (UC11).
 * Separated from persistence so quiz cycle flags are only mutated after AI succeeds.
 */
public final class QuizWordSelector {

  public record PoolWord(
      String id,
      String term,
      String meaning,
      boolean quizzedInCycle,
      LocalDateTime nextReviewAt,
      Double easeFactor
  ) {
    public boolean hasSrs() {
      return nextReviewAt != null && easeFactor != null;
    }

    public boolean isDue(LocalDateTime now) {
      return hasSrs() && !nextReviewAt.isAfter(now);
    }
  }

  public record SelectionPlan(
      List<PoolWord> selected,
      boolean cycleReset
  ) {
  }

  private QuizWordSelector() {
  }

  public static SelectionPlan select(
      List<PoolWord> pool,
      int count,
      LocalDateTime now,
      Random random) {
    List<PoolWord> unquizzed = pool.stream()
        .filter(w -> !w.quizzedInCycle())
        .toList();

    List<PoolWord> selected = new ArrayList<>(selectBySrsPriority(unquizzed, count, now));
    boolean cycleReset = false;

    if (selected.size() < count) {
      cycleReset = true;
      Set<String> chosenIds = new HashSet<>();
      for (PoolWord word : selected) {
        chosenIds.add(word.id());
      }
      List<PoolWord> remaining = pool.stream()
          .filter(w -> !chosenIds.contains(w.id()))
          .toList();
      selected.addAll(selectBySrsPriority(remaining, count - selected.size(), now));
    }

    shuffle(selected, random);
    return new SelectionPlan(List.copyOf(selected), cycleReset);
  }

  static List<PoolWord> selectBySrsPriority(
      List<PoolWord> pool,
      int count,
      LocalDateTime now) {
    if (count <= 0 || pool.isEmpty()) {
      return List.of();
    }

    List<PoolWord> due = pool.stream()
        .filter(w -> w.isDue(now))
        .sorted(Comparator.comparing(PoolWord::nextReviewAt))
        .toList();

    List<PoolWord> hard = pool.stream()
        .filter(w -> !w.isDue(now) && w.hasSrs())
        .sorted(Comparator.comparingDouble(PoolWord::easeFactor))
        .toList();

    List<PoolWord> rest = pool.stream()
        .filter(w -> !w.hasSrs())
        .toList();

    List<PoolWord> ordered = new ArrayList<>(due.size() + hard.size() + rest.size());
    ordered.addAll(due);
    ordered.addAll(hard);
    ordered.addAll(rest);

    return ordered.subList(0, Math.min(count, ordered.size()));
  }

  private static <T> void shuffle(List<T> list, Random random) {
    for (int i = list.size() - 1; i > 0; i--) {
      int j = random.nextInt(i + 1);
      T tmp = list.get(i);
      list.set(i, list.get(j));
      list.set(j, tmp);
    }
  }
}
