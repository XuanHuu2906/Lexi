package com.lexi.grammar.service;

import com.lexi.ai.workflow.TwoPhaseAiWorkflow;
import com.lexi.common.error.ResourceNotFoundException;
import com.lexi.grammar.ai.GrammarAiService;
import com.lexi.grammar.ai.GrammarPreviewResult;
import com.lexi.grammar.domain.GrammarRule;
import com.lexi.grammar.dto.GenerateGrammarExamplesRequest;
import com.lexi.grammar.dto.GenerateGrammarExamplesResponse;
import com.lexi.grammar.dto.GrammarResponse;
import com.lexi.grammar.repository.GrammarRuleRepository;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;

/**
 * Orchestrates AI-powered grammar endpoints without holding a DB transaction
 * across AI provider calls.
 */
@Service
public class GrammarAiWorkflowService {

  private final GrammarAiService grammarAiService;
  private final GrammarRuleRepository grammarRuleRepository;
  private final TwoPhaseAiWorkflow twoPhaseAiWorkflow;
  private final Clock clock;

  public GrammarAiWorkflowService(
      GrammarAiService grammarAiService,
      GrammarRuleRepository grammarRuleRepository,
      TwoPhaseAiWorkflow twoPhaseAiWorkflow,
      Clock clock) {
    this.grammarAiService = grammarAiService;
    this.grammarRuleRepository = grammarRuleRepository;
    this.twoPhaseAiWorkflow = twoPhaseAiWorkflow;
    this.clock = clock;
  }

  public GrammarPreviewResult preview(String rule) {
    return grammarAiService.normalizeGrammar(rule.trim());
  }

  public GenerateGrammarExamplesResponse generateExamples(
      String userId,
      String ruleId,
      GenerateGrammarExamplesRequest request) {
    int count = (request != null && request.count() != null) ? request.count() : 3;

    record RuleContext(String formula, String explanation) {}

    return twoPhaseAiWorkflow.executeWithReadOnlyPrepare(
        () -> {
          GrammarRule rule = grammarRuleRepository.findByIdAndUser_Id(ruleId, userId)
              .orElseThrow(() -> new ResourceNotFoundException("Grammar rule not found"));
          return new RuleContext(rule.getFormula(), rule.getExplanation());
        },
        ctx -> grammarAiService.generateExamples(ctx.formula(), ctx.explanation(), count),
        (ctx, aiResult) -> {
          GrammarRule rule = grammarRuleRepository.findByIdAndUser_Id(ruleId, userId)
              .orElseThrow(() -> new ResourceNotFoundException("Grammar rule not found"));
          LocalDateTime now = LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC);
          rule.appendExamples(aiResult.examples(), now);
          return new GenerateGrammarExamplesResponse(
              aiResult.examples(),
              GrammarResponse.from(rule));
        });
  }
}
