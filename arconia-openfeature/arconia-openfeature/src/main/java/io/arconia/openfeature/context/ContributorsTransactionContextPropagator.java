package io.arconia.openfeature.context;

import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import dev.openfeature.sdk.EvaluationContext;
import dev.openfeature.sdk.MutableContext;
import dev.openfeature.sdk.ThreadLocalTransactionContextPropagator;
import dev.openfeature.sdk.TransactionContextPropagator;

import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.util.Assert;

import io.arconia.core.annotations.Internal;

/**
 * A {@link TransactionContextPropagator} that builds the transaction context of each
 * evaluation from the {@link EvaluationContextContributor}s.
 * <p>
 * The transaction context is the layer of the evaluation context that OpenFeature defines
 * for a unit of work, such as an HTTP request. A context set explicitly through the
 * OpenFeature API is kept for the current thread and takes precedence over the contributed
 * data.
 * <p>
 * A contributor that fails is skipped, so that a flag evaluation never fails because of
 * it: the evaluation goes on with what the other contributors added.
 */
@Internal
public final class ContributorsTransactionContextPropagator implements TransactionContextPropagator {

    private static final Logger logger = LoggerFactory.getLogger(ContributorsTransactionContextPropagator.class);

    private final List<EvaluationContextContributor> contributors;

    private final Set<Class<?>> reportedContributors = ConcurrentHashMap.newKeySet();

    private final TransactionContextPropagator explicitContext = new ThreadLocalTransactionContextPropagator();

    public ContributorsTransactionContextPropagator(List<EvaluationContextContributor> contributors) {
        Assert.notNull(contributors, "contributors cannot be null");
        this.contributors = List.copyOf(contributors);
    }

    @Override
    @Nullable
    public EvaluationContext getTransactionContext() {
        EvaluationContext explicit = explicitContext.getTransactionContext();
        if (contributors.isEmpty()) {
            return explicit;
        }
        MutableContext contributed = new MutableContext();
        for (EvaluationContextContributor contributor : contributors) {
            try {
                contributor.contribute(contributed);
            } catch (RuntimeException ex) {
                reportFailure(contributor, ex);
            }
        }
        return explicit != null ? contributed.merge(explicit) : contributed;
    }

    @Override
    public void setTransactionContext(EvaluationContext evaluationContext) {
        explicitContext.setTransactionContext(evaluationContext);
    }

    /**
     * Logs the failure of a contributor. It is logged as a warning the first time only, since
     * it would otherwise be logged at every evaluation.
     */
    private void reportFailure(EvaluationContextContributor contributor, RuntimeException ex) {
        if (reportedContributors.add(contributor.getClass())) {
            logger.warn("The evaluation context contributor {} failed and is skipped. Further failures are logged at debug level",
                    contributor.getClass().getName(), ex);
        } else {
            logger.debug("The evaluation context contributor {} failed and is skipped", contributor.getClass().getName(), ex);
        }
    }

}
