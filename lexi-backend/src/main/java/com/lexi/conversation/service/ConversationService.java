package com.lexi.conversation.service;

import com.lexi.ai.workflow.TwoPhaseAiWorkflow;
import com.lexi.common.error.BadRequestException;
import com.lexi.common.error.ConflictException;
import com.lexi.common.error.ResourceNotFoundException;
import com.lexi.conversation.ai.ConversationAiService;
import com.lexi.conversation.ai.ConversationSummary;
import com.lexi.conversation.ai.ConversationTurnResult;
import com.lexi.conversation.domain.ConversationLog;
import com.lexi.conversation.domain.ConversationStatus;
import com.lexi.conversation.dto.ConversationDetailResponse;
import com.lexi.conversation.dto.ConversationListItemResponse;
import com.lexi.conversation.dto.EndConversationResponse;
import com.lexi.conversation.dto.StartConversationResponse;
import com.lexi.conversation.dto.TranscriptEntry;
import com.lexi.conversation.repository.ConversationLogRepository;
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
import java.util.ArrayList;
import java.util.List;

@Service
public class ConversationService {

  private final ConversationLogRepository conversationLogRepository;
  private final UserRepository userRepository;
  private final ConversationAiService conversationAiService;
  private final TwoPhaseAiWorkflow twoPhaseAiWorkflow;
  private final JsonMapper jsonMapper;
  private final Clock clock;

  public ConversationService(
      ConversationLogRepository conversationLogRepository,
      UserRepository userRepository,
      ConversationAiService conversationAiService,
      TwoPhaseAiWorkflow twoPhaseAiWorkflow,
      JsonMapper jsonMapper,
      Clock clock) {
    this.conversationLogRepository = conversationLogRepository;
    this.userRepository = userRepository;
    this.conversationAiService = conversationAiService;
    this.twoPhaseAiWorkflow = twoPhaseAiWorkflow;
    this.jsonMapper = jsonMapper;
    this.clock = clock;
  }

  public StartConversationResponse start(String userId, String scenario) {
    String cleanScenario = scenario.trim();

    return twoPhaseAiWorkflow.executeWithReadOnlyPrepare(
        () -> {
          if (!userRepository.existsById(userId)) {
            throw new ResourceNotFoundException("User not found");
          }
          return cleanScenario;
        },
        conversationAiService::open,
        (sc, opening) -> {
          User user = userRepository.findById(userId)
              .orElseThrow(() -> new ResourceNotFoundException("User not found"));
          LocalDateTime now = LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC);
          ConversationLog log = new ConversationLog(
              CUID.randomCUID1().toString(),
              user,
              sc,
              now);
          List<TranscriptEntry> initialTranscript = List.of(TranscriptEntry.assistant(opening));
          log.replaceTranscript(jsonMapper.valueToTree(initialTranscript), now);

          ConversationLog saved = conversationLogRepository.save(log);
          return new StartConversationResponse(
              saved.getId(),
              saved.getScenario(),
              saved.getStatus(),
              opening);
        });
  }

  /**
   * One turn: read transcript in short Tx1 -> call AI outside Tx -> lock row &
   * verify turn count in short Tx2 so concurrent replies fail with 409 Conflict
   * and AI failures never append a half-turn.
   */
  public ConversationTurnResult reply(String userId, String id, String message) {
    String cleanMessage = message.trim();

    record TurnSnapshot(String scenario, List<TranscriptEntry> history, int expectedTurnCount) {}

    return twoPhaseAiWorkflow.executeWithReadOnlyPrepare(
        () -> {
          ConversationLog log = conversationLogRepository.findByIdAndUser_Id(id, userId)
              .orElseThrow(() -> new ResourceNotFoundException("Conversation not found"));
          if (log.getStatus() == ConversationStatus.COMPLETED) {
            throw new BadRequestException("This conversation has ended");
          }
          List<TranscriptEntry> transcript = readTranscript(log.getTranscript());
          return new TurnSnapshot(log.getScenario(), transcript, transcript.size());
        },
        snapshot -> conversationAiService.reply(
            snapshot.scenario(),
            snapshot.history(),
            cleanMessage),
        (snapshot, turn) -> {
          ConversationLog log = conversationLogRepository.findByIdAndUser_IdForUpdate(id, userId)
              .orElseThrow(() -> new ResourceNotFoundException("Conversation not found"));
          if (log.getStatus() == ConversationStatus.COMPLETED) {
            throw new BadRequestException("This conversation has ended");
          }

          List<TranscriptEntry> currentTranscript = new ArrayList<>(readTranscript(log.getTranscript()));
          if (currentTranscript.size() != snapshot.expectedTurnCount()) {
            throw new ConflictException(
                "Conversation was updated concurrently; please retry");
          }

          currentTranscript.add(TranscriptEntry.user(cleanMessage));
          currentTranscript.add(TranscriptEntry.assistant(
              turn.reply(),
              turn.feedback(),
              turn.suggestion()));

          LocalDateTime now = LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC);
          log.replaceTranscript(jsonMapper.valueToTree(currentTranscript), now);
          return turn;
        });
  }

  public EndConversationResponse end(String userId, String id) {
    record EndSnapshot(String scenario, List<TranscriptEntry> transcript) {}

    return twoPhaseAiWorkflow.executeWithReadOnlyPrepare(
        () -> {
          ConversationLog log = conversationLogRepository.findByIdAndUser_Id(id, userId)
              .orElseThrow(() -> new ResourceNotFoundException("Conversation not found"));
          if (log.getStatus() == ConversationStatus.COMPLETED) {
            throw new BadRequestException("This conversation has already ended");
          }
          return new EndSnapshot(log.getScenario(), readTranscript(log.getTranscript()));
        },
        snapshot -> conversationAiService.summarize(snapshot.scenario(), snapshot.transcript()),
        (snapshot, summary) -> {
          ConversationLog log = conversationLogRepository.findByIdAndUser_IdForUpdate(id, userId)
              .orElseThrow(() -> new ResourceNotFoundException("Conversation not found"));
          if (log.getStatus() == ConversationStatus.COMPLETED) {
            throw new BadRequestException("This conversation has already ended");
          }
          LocalDateTime now = LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC);
          String summaryJson = jsonMapper.writeValueAsString(summary);
          log.complete(summaryJson, now);
          return new EndConversationResponse(summary);
        });
  }

  @Transactional(readOnly = true)
  public List<ConversationListItemResponse> list(String userId) {
    return conversationLogRepository.findAllByUser_IdOrderByCreatedAtDescIdDesc(userId)
        .stream()
        .map(log -> new ConversationListItemResponse(
            log.getId(),
            log.getScenario(),
            log.getStatus(),
            log.getCreatedAt().toInstant(ZoneOffset.UTC),
            log.getUpdatedAt().toInstant(ZoneOffset.UTC)))
        .toList();
  }

  @Transactional(readOnly = true)
  public ConversationDetailResponse get(String userId, String id) {
    ConversationLog log = conversationLogRepository.findByIdAndUser_Id(id, userId)
        .orElseThrow(() -> new ResourceNotFoundException("Conversation not found"));

    ConversationSummary feedback = (log.getFeedback() != null && !log.getFeedback().isBlank())
        ? jsonMapper.readValue(log.getFeedback(), ConversationSummary.class)
        : null;

    return new ConversationDetailResponse(
        log.getId(),
        log.getScenario(),
        log.getStatus(),
        readTranscript(log.getTranscript()),
        feedback,
        log.getCreatedAt().toInstant(ZoneOffset.UTC));
  }

  private List<TranscriptEntry> readTranscript(JsonNode node) {
    if (node == null || !node.isArray()) {
      return List.of();
    }
    List<TranscriptEntry> result = new ArrayList<>(node.size());
    for (JsonNode item : node) {
      result.add(jsonMapper.treeToValue(item, TranscriptEntry.class));
    }
    return result;
  }
}
