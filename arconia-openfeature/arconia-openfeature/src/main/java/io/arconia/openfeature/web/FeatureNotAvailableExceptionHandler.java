package io.arconia.openfeature.web;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import io.arconia.openfeature.gate.FeatureNotAvailableException;

/**
 * Answers a request for a feature that is off with {@code 404 Not Found}, as if the feature
 * didn't exist. The response doesn't name the flag.
 * <p>
 * The handler has a high precedence, so that a handler of the application for every
 * exception doesn't turn a feature that is off into a server error. To answer differently,
 * define a bean of this type that overrides {@link #handleFeatureNotAvailable}.
 */
@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE + 100)
public class FeatureNotAvailableExceptionHandler {

    private static final Logger logger = LoggerFactory.getLogger(FeatureNotAvailableExceptionHandler.class);

    @ExceptionHandler(FeatureNotAvailableException.class)
    protected ProblemDetail handleFeatureNotAvailable(FeatureNotAvailableException exception) {
        logger.debug("Responding with 404 because the feature '{}' is not available", exception.getFeatureKey());
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, "The requested feature is not available");
    }

}
