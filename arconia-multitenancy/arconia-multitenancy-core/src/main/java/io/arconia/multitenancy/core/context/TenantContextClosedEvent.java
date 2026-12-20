package io.arconia.multitenancy.core.context;

/**
 * A {@link TenantEvent} which indicates the context for the current tenant has been
 * closed.
 */
public final class TenantContextClosedEvent extends TenantEvent {

    public TenantContextClosedEvent(String tenantIdentifier, Object source) {
        super(tenantIdentifier, source);
    }

}
