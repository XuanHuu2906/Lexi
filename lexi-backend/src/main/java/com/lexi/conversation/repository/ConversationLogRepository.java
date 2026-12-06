package com.lexi.conversation.repository;

import com.lexi.conversation.domain.ConversationLog;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ConversationLogRepository
    extends JpaRepository<ConversationLog, String> {

  List<ConversationLog> findAllByUser_IdOrderByCreatedAtDescIdDesc(String userId);

  Optional<ConversationLog> findByIdAndUser_Id(String id, String userId);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("""
      SELECT c
      FROM ConversationLog c
      WHERE c.id = :id
        AND c.user.id = :userId
      """)
  Optional<ConversationLog> findByIdAndUser_IdForUpdate(
      @Param("id") String id,
      @Param("userId") String userId);
}
