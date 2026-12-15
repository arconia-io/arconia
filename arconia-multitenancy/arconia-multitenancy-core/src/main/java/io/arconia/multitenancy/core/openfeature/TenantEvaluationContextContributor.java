package io.arconia.multitenancy.core.openfeature;

import dev.openfeature.sdk.MutableContext;

import io.arconia.multitenancy.core.context.TenantContext;
import io.arconia.openfeature.context.EvaluationContextAttributes;
import io.arconia.openfeature.context.EvaluationContextContributor;

/**
 * Adds the identifier of the current tenant to the context of every feature flag
 * evaluation, so that flags can be turned on for some tenants only. Nothing is added when
 * no tenant is bound to the current context.
 *
 * @see EvaluationContextAttributes#TENANT_ID
 */
public final class TenantEvaluationContextContributor implements EvaluationContextContributor {

    @Override
    public void contribute(MutableContext context) {
        String tenantIdentifier = TenantContext.getTenantIdentifier();
        if (tenantIdentifier != null) {
            context.add(EvaluationContextAttributes.TENANT_ID, tenantIdentifier);
        }
    }

}
