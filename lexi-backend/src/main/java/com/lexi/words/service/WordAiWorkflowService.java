package com.lexi.words.service;

import com.lexi.ai.workflow.TwoPhaseAiWorkflow;
import com.lexi.common.error.BadRequestException;
import com.lexi.common.error.ResourceNotFoundException;
import com.lexi.review.domain.SrsData;
import com.lexi.review.repository.SrsDataRepository;
import com.lexi.users.domain.Setting;
import com.lexi.users.repository.SettingRepository;
import com.lexi.words.ai.DictionaryExample;
import com.lexi.words.ai.DictionaryResult;
import com.lexi.words.ai.SynonymItem;
import com.lexi.words.ai.VocabVerifyResult;
import com.lexi.words.ai.VocabularyAiService;
import com.lexi.words.ai.WordExamplesResult;
import com.lexi.words.domain.ToeicWord;
import com.lexi.words.domain.Word;
import com.lexi.words.dto.BatchLookupItem;
import com.lexi.words.dto.CreateWordRequest;
import com.lexi.words.dto.GenerateWordExamplesRequest;
import com.lexi.words.dto.GenerateWordExamplesResponse;
import com.lexi.words.dto.LookupBatchRequest;
import com.lexi.words.dto.LookupBatchResponse;
import com.lexi.words.dto.LookupWordRequest;
import com.lexi.words.dto.QuickAddSynonymResponse;
import com.lexi.words.dto.QuickAddWordRequest;
import com.lexi.words.dto.QuickAddWordResponse;
import com.lexi.words.dto.VerifyWordRequest;
import com.lexi.words.dto.WordResponse;
import com.lexi.words.repository.ToeicWordRepository;
import com.lexi.words.repository.WordRepository;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Orchestrates AI-powered vocabulary endpoints without ever holding a DB
 * transaction open across AI provider calls.
 */
@Service
public class WordAiWorkflowService {

  private final VocabularyAiService vocabularyAiService;
  private final WordService wordService;
  private final WordRepository wordRepository;
  private final SrsDataRepository srsDataRepository;
  private final ToeicWordRepository toeicWordRepository;
  private final SettingRepository settingRepository;
  private final TwoPhaseAiWorkflow twoPhaseAiWorkflow;
  private final Clock clock;

  public WordAiWorkflowService(
      VocabularyAiService vocabularyAiService,
      WordService wordService,
      WordRepository wordRepository,
      SrsDataRepository srsDataRepository,
      ToeicWordRepository toeicWordRepository,
      SettingRepository settingRepository,
      TwoPhaseAiWorkflow twoPhaseAiWorkflow,
      Clock clock) {
    this.vocabularyAiService = vocabularyAiService;
    this.wordService = wordService;
    this.wordRepository = wordRepository;
    this.srsDataRepository = srsDataRepository;
    this.toeicWordRepository = toeicWordRepository;
    this.settingRepository = settingRepository;
    this.twoPhaseAiWorkflow = twoPhaseAiWorkflow;
    this.clock = clock;
  }

  public DictionaryResult lookup(LookupWordRequest request) {
    return vocabularyAiService.dictionary(request.term().trim(), request.level());
  }

  public LookupBatchResponse lookupBatch(LookupBatchRequest request) {
    List<String> terms = LookupTermParser.parse(request.text());
    if (terms.isEmpty()) {
      throw new BadRequestException("No words found to look up");
    }

    List<BatchLookupItem> items = terms.stream()
        .map(term -> {
          try {
            DictionaryResult result = vocabularyAiService.dictionary(term, request.level());
            return new BatchLookupItem(term, result, null);
          } catch (RuntimeException ex) {
            return new BatchLookupItem(term, null, "Lookup failed");
          }
        })
        .toList();

    return new LookupBatchResponse(items);
  }

  public VocabVerifyResult verify(VerifyWordRequest request) {
    return vocabularyAiService.verifyVocab(
        request.term().trim(),
        request.meaning(),
        request.level());
  }

  public QuickAddWordResponse quickAdd(String userId, QuickAddWordRequest request) {
    String text = request.text();
    int colonIdx = text.indexOf(':');
    if (colonIdx == -1) {
      throw new BadRequestException("Use the format \"term: meaning\"");
    }
    String term = text.substring(0, colonIdx).trim();
    String meaning = text.substring(colonIdx + 1).trim();
    if (term.isEmpty() || meaning.isEmpty()) {
      throw new BadRequestException("Use the format \"term: meaning\"");
    }

    return twoPhaseAiWorkflow.execute(
        () -> wordService.create(
            userId,
            new CreateWordRequest(
                term,
                meaning,
                null,
                null,
                null,
                null,
                null,
                request.topic(),
                null)),
        createdWord -> {
          try {
            return vocabularyAiService.synonyms(term, meaning, 6).synonyms();
          } catch (RuntimeException ex) {
            // Synonym suggestions are a bonus — never fail the save if AI errors.
            return List.<SynonymItem>of();
          }
        },
        (createdWord, aiSynonyms) -> {
          Set<String> toeicSet = findToeicTerms(term, aiSynonyms);
          boolean isToeicTerm = toeicSet.contains(TermNormalizer.normalize(term));

          List<QuickAddSynonymResponse> enrichedSynonyms = aiSynonyms.stream()
              .map(item -> new QuickAddSynonymResponse(
                  item.word(),
                  item.meaning(),
                  toeicSet.contains(TermNormalizer.normalize(item.word()))))
              .sorted(Comparator.comparing(QuickAddSynonymResponse::isToeic).reversed())
              .toList();

          WordResponse finalWord = createdWord;
          if (!enrichedSynonyms.isEmpty() && createdWord.synonyms().isEmpty()) {
            Word entity = wordRepository.findByIdAndUser_Id(createdWord.id(), userId)
                .orElseThrow(() -> new ResourceNotFoundException("Word not found"));
            LocalDateTime now = LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC);
            List<String> synonymWords = enrichedSynonyms.stream()
                .map(QuickAddSynonymResponse::word)
                .toList();
            if (entity.replaceSynonymsIfEmpty(synonymWords, now)) {
              SrsData srsData = srsDataRepository.findByWord_Id(entity.getId())
                  .orElseThrow(() -> new IllegalStateException(
                      "Missing SRS data for Word " + entity.getId()));
              finalWord = WordResponse.from(entity, srsData);
            }
          }

          return new QuickAddWordResponse(finalWord, isToeicTerm, enrichedSynonyms);
        });
  }

  public GenerateWordExamplesResponse generateExamples(
      String userId,
      String wordId,
      GenerateWordExamplesRequest request) {
    int count = (request != null && request.count() != null) ? request.count() : 3;

    record WordExampleContext(String term, String meaning, List<String> topics) {}

    return twoPhaseAiWorkflow.executeWithReadOnlyPrepare(
        () -> {
          Word word = wordRepository.findByIdAndUser_Id(wordId, userId)
              .orElseThrow(() -> new ResourceNotFoundException("Word not found"));
          List<String> topics = settingRepository.findByUser_Id(userId)
              .map(Setting::getTopics)
              .orElse(List.of());
          return new WordExampleContext(word.getTerm(), word.getMeaning(), topics);
        },
        ctx -> vocabularyAiService.examples(ctx.term(), ctx.meaning(), ctx.topics(), count),
        (ctx, aiResult) -> {
          Word word = wordRepository.findByIdAndUser_Id(wordId, userId)
              .orElseThrow(() -> new ResourceNotFoundException("Word not found"));
          List<String> formatted = aiResult.examples().stream()
              .map(ex -> ex.en().trim() + " — " + ex.vi().trim())
              .toList();
          LocalDateTime now = LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC);
          word.appendExamples(formatted, now);
          SrsData srsData = srsDataRepository.findByWord_Id(word.getId())
              .orElseThrow(() -> new IllegalStateException(
                  "Missing SRS data for Word " + word.getId()));
          return new GenerateWordExamplesResponse(
              aiResult.examples(),
              WordResponse.from(word, srsData));
        });
  }

  private Set<String> findToeicTerms(String term, List<SynonymItem> synonyms) {
    Set<String> normalized = synonyms.stream()
        .map(s -> TermNormalizer.normalize(s.word()))
        .filter(s -> !s.isEmpty())
        .collect(Collectors.toSet());
    String normalizedTerm = TermNormalizer.normalize(term);
    if (!normalizedTerm.isEmpty()) {
      normalized.add(normalizedTerm);
    }
    if (normalized.isEmpty()) {
      return Set.of();
    }
    return toeicWordRepository.findAllByTermIn(normalized)
        .stream()
        .map(ToeicWord::getTerm)
        .collect(Collectors.toSet());
  }
}
