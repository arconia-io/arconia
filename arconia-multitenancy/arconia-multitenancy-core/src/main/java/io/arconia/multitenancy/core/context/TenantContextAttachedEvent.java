package io.arconia.multitenancy.core.context;

/**
 * A {@link TenantEvent} which indicates a tenant has been attached to the current
 * context.
 */
public final class TenantContextAttachedEvent extends TenantEvent {

    public TenantContextAttachedEvent(String tenantIdentifier, Object source) {
        super(tenantIdentifier, source);
    }

}
