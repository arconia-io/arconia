package io.arconia.openfeature.context;

/**
 * Names of the evaluation context attributes that Arconia sets or understands.
 */
public final class EvaluationContextAttributes {

    /**
     * Version of the running application. Arconia adds it to every evaluation when the
     * version is known.
     */
    public static final String APPLICATION_VERSION = "applicationVersion";

    /**
     * Identifier of the tenant on whose behalf a flag is evaluated.
     */
    public static final String TENANT_ID = "tenantId";

    private EvaluationContextAttributes() {}

}
