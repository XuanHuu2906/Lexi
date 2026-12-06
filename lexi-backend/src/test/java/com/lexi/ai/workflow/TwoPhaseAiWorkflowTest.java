package com.lexi.ai.workflow;

import com.lexi.ai.error.AiProviderException;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.AbstractPlatformTransactionManager;
import org.springframework.transaction.support.DefaultTransactionStatus;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TwoPhaseAiWorkflowTest {

  static class TrackingTransactionManager extends AbstractPlatformTransactionManager {
    int begins = 0;
    int commits = 0;
    int rollbacks = 0;

    @Override
    protected Object doGetTransaction() {
      return new Object();
    }

    @Override
    protected void doBegin(Object transaction, TransactionDefinition definition) {
      begins++;
    }

    @Override
    protected void doCommit(DefaultTransactionStatus status) {
      commits++;
    }

    @Override
    protected void doRollback(DefaultTransactionStatus status) {
      rollbacks++;
    }
  }

  @Test
  void shouldNotHoldDatabaseTransactionDuringAiCall() {
    TrackingTransactionManager txManager = new TrackingTransactionManager();
    TwoPhaseAiWorkflow workflow = new TwoPhaseAiWorkflow(txManager);

    List<Boolean> txStates = new ArrayList<>();

    String result = workflow.execute(
        () -> {
          txStates.add(TransactionSynchronizationManager.isActualTransactionActive());
          return "prepared-id";
        },
        prepared -> {
          txStates.add(TransactionSynchronizationManager.isActualTransactionActive());
          assertThat(txManager.commits).isEqualTo(1);
          return "ai-output-for-" + prepared;
        },
        (prepared, aiOutput) -> {
          txStates.add(TransactionSynchronizationManager.isActualTransactionActive());
          return aiOutput + "-saved";
        });

    assertThat(result).isEqualTo("ai-output-for-prepared-id-saved");
    assertThat(txStates).containsExactly(true, false, true);
    assertThat(txManager.begins).isEqualTo(2);
    assertThat(txManager.commits).isEqualTo(2);
    assertThat(txManager.rollbacks).isZero();
  }

  @Test
  void shouldSkipFinalizeWhenAiCallFails() {
    TrackingTransactionManager txManager = new TrackingTransactionManager();
    TwoPhaseAiWorkflow workflow = new TwoPhaseAiWorkflow(txManager);
    AtomicBoolean finalizeCalled = new AtomicBoolean(false);

    assertThatThrownBy(() -> workflow.execute(
        () -> "prepared",
        prepared -> {
          throw new AiProviderException("provider down", 502);
        },
        (prepared, aiOutput) -> {
          finalizeCalled.set(true);
          return "should-not-run";
        }))
        .isInstanceOf(AiProviderException.class);

    assertThat(finalizeCalled.get()).isFalse();
    assertThat(txManager.begins).isEqualTo(1);
    assertThat(txManager.commits).isEqualTo(1);
  }

  @Test
  void shouldRejectInvocationInsideAnExistingTransaction() {
    PlatformTransactionManager txManager = new TrackingTransactionManager();
    TwoPhaseAiWorkflow workflow = new TwoPhaseAiWorkflow(txManager);
    TransactionTemplate outerTx = new TransactionTemplate(txManager);

    assertThatThrownBy(() -> outerTx.execute(status -> workflow.execute(
        () -> "p",
        p -> "a",
        (p, a) -> "r")))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("active database transaction");
  }
}
