package com.lexi.words.ai;

import com.lexi.ai.gateway.AiGateway;
import com.lexi.ai.gateway.AiOutputFormat;
import com.lexi.ai.gateway.AiRequest;
import com.lexi.ai.gateway.AiResponse;
import com.lexi.ai.validation.AiSchemaValidator;
import com.lexi.users.domain.CefrLevel;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Set;

@Service
public class VocabularyAiService {

  private static final Set<String> VALID_VERDICTS = Set.of("match", "mismatch", "none");

  private final AiGateway aiGateway;
  private final AiSchemaValidator schemaValidator;

  public VocabularyAiService(AiGateway aiGateway, AiSchemaValidator schemaValidator) {
    this.aiGateway = aiGateway;
    this.schemaValidator = schemaValidator;
  }

  public DictionaryResult dictionary(String term, CefrLevel level) {
    CefrLevel effectiveLevel = level != null ? level : CefrLevel.B1;
    String systemPrompt =
        "You are a bidirectional English–Vietnamese dictionary for a learner at CEFR level "
            + effectiveLevel.name() + ". "
            + "The input may be an English word/phrase OR a Vietnamese word/phrase. "
            + "If the input is Vietnamese, treat it as a request for the English equivalent: set \"term\" to the "
            + "most natural English word/phrase for it, and base every other field on that English word. "
            + "If the input is already English, set \"term\" to that English word. "
            + "Always return a single valid JSON object with fields: term, partOfSpeech, phonetic, meaning, "
            + "meaningEn, examples ([{en, vi}]), synonyms ([string]), antonyms ([string]), contextNote. "
            + "Leave a field as an empty string or empty array when not applicable.";

    AiResponse response = aiGateway.generate(new AiRequest(
        "vocab_lookup",
        systemPrompt,
        "Tra từ: \"" + term + "\"",
        AiOutputFormat.JSON));

    return schemaValidator.parseAndValidate(response.content(), DictionaryResult.class);
  }

  public VocabVerifyResult verifyVocab(String term, String userMeaning, CefrLevel level) {
    CefrLevel effectiveLevel = level != null ? level : CefrLevel.B1;
    String trimmedMeaning = userMeaning != null ? userMeaning.trim() : "";

    String systemPrompt =
        "You are an English–Vietnamese dictionary AND validator for a learner at CEFR level "
            + effectiveLevel.name() + ". "
            + "1) VALIDATE: set isValid=true only if the term is a real English word or phrase; "
            + "set correctedTerm to the spell-corrected form; set meaningVerdict to \"match\", \"mismatch\", or \"none\". "
            + "2) EXPLAIN: return authoritative Vietnamese meaning, IPA phonetic, partOfSpeech, meaningEn, "
            + "2–3 examples ([{en, vi}]), synonyms, antonyms, and contextNote. "
            + "Return a single valid JSON object with fields: isValid, correctedTerm, meaningVerdict, "
            + "partOfSpeech, phonetic, meaning, meaningEn, examples, synonyms, antonyms, contextNote.";

    String userPrompt = trimmedMeaning.isEmpty()
        ? "Từ: \"" + term + "\""
        : "Từ: \"" + term + "\"\nNghĩa người học nhập: \"" + trimmedMeaning + "\"";

    AiResponse response = aiGateway.generate(new AiRequest(
        "vocab_verify",
        systemPrompt,
        userPrompt,
        AiOutputFormat.JSON));

    return schemaValidator.parseAndValidate(
        response.content(),
        VocabVerifyResult.class,
        result -> {
          if (!VALID_VERDICTS.contains(result.meaningVerdict())) {
            throw new IllegalArgumentException(
                "meaningVerdict must be one of match, mismatch, none");
          }
        });
  }

  public SynonymResult synonyms(String word, String meaning, int limit) {
    int effectiveLimit = limit > 0 ? limit : 6;
    String ctx = (meaning != null && !meaning.isBlank()) ? " (nghĩa: " + meaning.trim() + ")" : "";
    String systemPrompt =
        "You expand a learner's vocabulary by word-cluster for the TOEIC exam. "
            + "Given a word, return up to " + effectiveLimit + " common synonyms or same-field words "
            + "frequently seen in TOEIC, each with a short Vietnamese meaning. "
            + "Return a single valid JSON object with fields: word, synonyms ([{word, meaning}]).";

    AiResponse response = aiGateway.generate(new AiRequest(
        "vocab_synonyms",
        systemPrompt,
        "Từ: \"" + word + "\"" + ctx,
        AiOutputFormat.JSON));

    return schemaValidator.parseAndValidate(response.content(), SynonymResult.class);
  }

  public WordExamplesResult examples(String word, String meaning, List<String> topics, int count) {
    int effectiveCount = count > 0 ? count : 3;
    String topicStr = (topics != null && !topics.isEmpty())
        ? String.join(", ", topics)
        : "daily life";
    String ctx = (meaning != null && !meaning.isBlank()) ? " (nghĩa: " + meaning.trim() + ")" : "";

    String systemPrompt =
        "You write example sentences that help a Vietnamese learner remember a word. "
            + "Produce " + effectiveCount + " natural example sentences using the target word, "
            + "themed around the learner's favourite topics: " + topicStr + ". "
            + "Return a single valid JSON object with fields: word, examples ([{en, vi}]).";

    AiResponse response = aiGateway.generate(new AiRequest(
        "vocab_examples",
        systemPrompt,
        "Từ: \"" + word + "\"" + ctx,
        AiOutputFormat.JSON));

    return schemaValidator.parseAndValidate(response.content(), WordExamplesResult.class);
  }
}
