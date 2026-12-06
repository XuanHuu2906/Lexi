package com.lexi.quiz.repository;

import com.lexi.quiz.domain.QuizResult;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface QuizResultRepository
    extends JpaRepository<QuizResult, String> {

  Optional<QuizResult> findByIdAndUser_Id(String id, String userId);

  Optional<QuizResult> findFirstByUser_IdOrderByCreatedAtDescIdDesc(String userId);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("""
      SELECT q
      FROM QuizResult q
      WHERE q.id = :id
        AND q.user.id = :userId
      """)
  Optional<QuizResult> findByIdAndUser_IdForUpdate(
      @Param("id") String id,
      @Param("userId") String userId);
}
