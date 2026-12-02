package ua.beauty.exception;

import ua.beauty.web.FieldViolation;

import java.util.List;

/**
 * Unchecked exception mapped to HTTP 400 Bad Request carrying all Bean Validation violations.
 */
public class ValidationException extends ApiException {

    public ValidationException(String technicalMessage, List<FieldViolation> violations) {
        super(400, "Bad Request", technicalMessage, "Тіло запиту не пройшло валідацію", violations);
    }
}
