package com.lexi.ai.workflow;

import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.Objects;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Enforces the two-phase AI workflow pattern so database connections and locks
 * are never held open across slow AI provider HTTP calls:
 * <ol>
 *   <li>Short DB transaction: read or reserve state, then commit.</li>
 *   <li>No DB transaction: invoke AI provider and validate response.</li>
 *   <li>Short DB transaction: persist finalized state.</li>
 * </ol>
 */
@Component
public class TwoPhaseAiWorkflow {

  private final TransactionTemplate writeTx;
  private final TransactionTemplate readOnlyTx;

  public TwoPhaseAiWorkflow(PlatformTransactionManager transactionManager) {
    Objects.requireNonNull(transactionManager, "transactionManager must not be null");
    this.writeTx = new TransactionTemplate(transactionManager);
    this.writeTx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRED);

    this.readOnlyTx = new TransactionTemplate(transactionManager);
    this.readOnlyTx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRED);
    this.readOnlyTx.setReadOnly(true);
  }

  public <P, A, R> R execute(
      Supplier<P> prepareInTx,
      Function<P, A> callAiOutsideTx,
      BiFunction<P, A, R> finalizeInTx) {
    return execute(false, prepareInTx, callAiOutsideTx, finalizeInTx);
  }

  public <P, A, R> R executeWithReadOnlyPrepare(
      Supplier<P> prepareInReadOnlyTx,
      Function<P, A> callAiOutsideTx,
      BiFunction<P, A, R> finalizeInTx) {
    return execute(true, prepareInReadOnlyTx, callAiOutsideTx, finalizeInTx);
  }

  private <P, A, R> R execute(
      boolean readOnlyPrepare,
      Supplier<P> prepareInTx,
      Function<P, A> callAiOutsideTx,
      BiFunction<P, A, R> finalizeInTx) {
    Objects.requireNonNull(prepareInTx, "prepareInTx must not be null");
    Objects.requireNonNull(callAiOutsideTx, "callAiOutsideTx must not be null");
    Objects.requireNonNull(finalizeInTx, "finalizeInTx must not be null");

    if (TransactionSynchronizationManager.isActualTransactionActive()) {
      throw new IllegalStateException(
          "TwoPhaseAiWorkflow must not be called inside an active database transaction");
    }

    TransactionTemplate prepareTemplate = readOnlyPrepare ? readOnlyTx : writeTx;
    P prepared = prepareTemplate.execute(status -> prepareInTx.get());

    A aiResult = callAiOutsideTx.apply(prepared);

    return writeTx.execute(status -> finalizeInTx.apply(prepared, aiResult));
  }
}
