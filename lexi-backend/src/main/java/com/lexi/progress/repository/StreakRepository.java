package com.lexi.progress.repository;

import com.lexi.progress.domain.Streak;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface StreakRepository
    extends JpaRepository<Streak, String> {

  Optional<Streak> findByUser_Id(String userId);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("SELECT s FROM Streak s WHERE s.user.id = :userId")
  Optional<Streak> findByUser_IdForUpdate(@Param("userId") String userId);
}
