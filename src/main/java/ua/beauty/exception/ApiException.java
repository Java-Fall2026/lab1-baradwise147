package ua.beauty.exception;

import ua.beauty.web.FieldViolation;

import java.util.List;

/**
 * Base unchecked exception for HTTP-mapped REST API errors.
 * Carries the HTTP status code, standard English status phrase, Ukrainian user-facing message,
 * and optional validation violations so {@code ErrorHandlingFilter} can translate it uniformly.
 */
public abstract class ApiException extends RuntimeException {

    private final int status;
    private final String error;
    private final String userMessage;
    private final List<FieldViolation> violations;

    protected ApiException(int status, String error, String technicalMessage,
                           String userMessage, List<FieldViolation> violations) {
        super(technicalMessage);
        this.status = status;
        this.error = error;
        this.userMessage = userMessage;
        this.violations = (violations == null) ? List.of() : List.copyOf(violations);
    }

    public int getStatus() {
        return status;
    }

    public String getError() {
        return error;
    }

    public String getUserMessage() {
        return userMessage;
    }

    public List<FieldViolation> getViolations() {
        return violations;
    }
}
