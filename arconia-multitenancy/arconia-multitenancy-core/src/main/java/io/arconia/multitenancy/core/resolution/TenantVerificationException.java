package io.arconia.multitenancy.core.resolution;

/**
 * Thrown when tenant verification fails.
 */
public class TenantVerificationException extends IllegalStateException {

    public TenantVerificationException() {
        super("Tenant verification failed");
    }

    public TenantVerificationException(String message) {
        super(message);
    }

    public TenantVerificationException(String message, Throwable cause) {
        super(message, cause);
    }

}
