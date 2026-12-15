package io.arconia.openfeature.context;

import dev.openfeature.sdk.MutableContext;

/**
 * Contributes data about the current unit of work, such as the request being handled, to
 * the context of every flag evaluation. A contributor can add attributes and set the
 * targeting key.
 * <p>
 * The contributors defined as beans run in order at each evaluation, so a contributor reads
 * its data from where the application keeps it for the current thread. Data passed
 * explicitly at an evaluation takes precedence over the contributed data.
 * <p>
 * A contributor that throws an exception is skipped for that evaluation, which goes on
 * without the rest of its data.
 */
@FunctionalInterface
public interface EvaluationContextContributor {

    void contribute(MutableContext context);

}
