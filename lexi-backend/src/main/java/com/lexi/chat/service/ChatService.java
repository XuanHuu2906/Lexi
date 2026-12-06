package com.lexi.chat.service;

import com.lexi.chat.domain.ChatKind;
import com.lexi.chat.domain.ChatThread;
import com.lexi.chat.dto.ChatThreadDetailResponse;
import com.lexi.chat.dto.ChatThreadListItemResponse;
import com.lexi.chat.dto.ChatThreadMutationResponse;
import com.lexi.chat.dto.CreateChatThreadRequest;
import com.lexi.chat.dto.DeleteChatThreadResponse;
import com.lexi.chat.dto.UpdateChatThreadRequest;
import com.lexi.chat.repository.ChatThreadRepository;
import com.lexi.common.error.BadRequestException;
import com.lexi.common.error.ResourceNotFoundException;
import com.lexi.users.domain.User;
import com.lexi.users.repository.UserRepository;
import io.github.thibaultmeyer.cuid.CUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;

@Service
public class ChatService {

  private final ChatThreadRepository chatThreadRepository;
  private final UserRepository userRepository;
  private final JsonMapper jsonMapper;
  private final Clock clock;

  public ChatService(
      ChatThreadRepository chatThreadRepository,
      UserRepository userRepository,
      JsonMapper jsonMapper,
      Clock clock) {
    this.chatThreadRepository = chatThreadRepository;
    this.userRepository = userRepository;
    this.jsonMapper = jsonMapper;
    this.clock = clock;
  }

  @Transactional(readOnly = true)
  public List<ChatThreadListItemResponse> list(String userId, ChatKind kind) {
    return chatThreadRepository
        .findAllByUser_IdAndKindOrderByUpdatedAtDescIdDesc(userId, kind)
        .stream()
        .map(t -> new ChatThreadListItemResponse(
            t.getId(),
            t.getKind(),
            t.getTitle(),
            t.getCreatedAt().toInstant(ZoneOffset.UTC),
            t.getUpdatedAt().toInstant(ZoneOffset.UTC)))
        .toList();
  }

  @Transactional(readOnly = true)
  public ChatThreadDetailResponse get(String userId, String id) {
    ChatThread thread = findOwned(userId, id);
    return new ChatThreadDetailResponse(
        thread.getId(),
        thread.getKind(),
        thread.getTitle(),
        thread.getMessages(),
        thread.getCreatedAt().toInstant(ZoneOffset.UTC),
        thread.getUpdatedAt().toInstant(ZoneOffset.UTC));
  }

  @Transactional
  public ChatThreadMutationResponse create(String userId, CreateChatThreadRequest request) {
    User user = userRepository.findById(userId)
        .orElseThrow(() -> new ResourceNotFoundException("User not found"));
    LocalDateTime now = LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC);
    JsonNode messagesJson = jsonMapper.valueToTree(request.messages());

    ChatThread thread = new ChatThread(
        CUID.randomCUID1().toString(),
        user,
        request.kind(),
        request.title().trim(),
        messagesJson,
        now);

    ChatThread saved = chatThreadRepository.save(thread);
    return new ChatThreadMutationResponse(
        saved.getId(),
        saved.getKind(),
        saved.getTitle(),
        saved.getUpdatedAt().toInstant(ZoneOffset.UTC));
  }

  @Transactional
  public ChatThreadMutationResponse update(
      String userId,
      String id,
      UpdateChatThreadRequest request) {
    ChatThread thread = findOwned(userId, id);
    LocalDateTime now = LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC);
    JsonNode messagesJson = jsonMapper.valueToTree(request.messages());

    thread.replaceMessages(messagesJson, now);
    if (request.title() != null) {
      if (request.title().isBlank()) {
        throw new BadRequestException("title must not be blank");
      }
      thread.updateTitle(request.title().trim(), now);
    }

    return new ChatThreadMutationResponse(
        thread.getId(),
        thread.getKind(),
        thread.getTitle(),
        thread.getUpdatedAt().toInstant(ZoneOffset.UTC));
  }

  @Transactional
  public DeleteChatThreadResponse remove(String userId, String id) {
    ChatThread thread = findOwned(userId, id);
    chatThreadRepository.delete(thread);
    return new DeleteChatThreadResponse(id);
  }

  private ChatThread findOwned(String userId, String id) {
    return chatThreadRepository.findByIdAndUser_Id(id, userId)
        .orElseThrow(() -> new ResourceNotFoundException("Chat thread not found"));
  }
}
