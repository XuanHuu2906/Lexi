package com.lexi.chat.repository;

import com.lexi.chat.domain.ChatKind;
import com.lexi.chat.domain.ChatThread;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ChatThreadRepository
    extends JpaRepository<ChatThread, String> {

  List<ChatThread> findAllByUser_IdAndKindOrderByUpdatedAtDescIdDesc(
      String userId,
      ChatKind kind);

  Optional<ChatThread> findByIdAndUser_Id(String id, String userId);
}
