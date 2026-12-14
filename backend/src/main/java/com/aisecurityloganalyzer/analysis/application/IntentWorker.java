package com.aisecurityloganalyzer.analysis.application;

import com.aisecurityloganalyzer.analysis.repository.AutomationRepository;
import com.aisecurityloganalyzer.common.WorkerPool;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;


@Component
@ConditionalOnWebApplication
class IntentWorker extends WorkerPool {
    private final AutomationRepository store;
    private final AutomationService automation;
    private final TransactionTemplate tx;

    IntentWorker(AutomationRepository store, AutomationService automation, PlatformTransactionManager manager, Environment env) {
        super("analysis-dispatch",1,250,env);
        this.store = store;
        this.automation = automation;
        tx = new TransactionTemplate(manager);
        tx.setIsolationLevel(TransactionDefinition.ISOLATION_REPEATABLE_READ);
        tx.setTimeout(5);
    }

    @Override protected void runOne() {
        try {
            var dispatched = tx.execute(status -> store.next().map(intent -> {
                try {
                    claimed(intent.waitMs(), intent.failures() > 0, () -> automation.schedule(intent));
                    return intent;
                } catch (RuntimeException problem) {
                    throw new DispatchFailure(intent.id(), problem);
                }
            }));
            if (dispatched != null && dispatched.isPresent()) record(Outcome.COMPLETED);
        } catch (DispatchFailure failure) {
            record(Outcome.FAILED);
            LoggerFactory.getLogger(getClass()).warn("DISPATCH_ERROR intent={} cause={}",
                    failure.id, failure.getCause().getClass().getSimpleName());
            if (!Thread.currentThread().isInterrupted()) tx.executeWithoutResult(status -> store.failed(failure.id));
        }
    }

    private static class DispatchFailure extends RuntimeException {
        private final long id;
        DispatchFailure(long id, RuntimeException cause) { super(cause); this.id = id; }
    }
}
