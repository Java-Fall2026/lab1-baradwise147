package ua.beauty.exception;

import java.util.List;

/**
 * Unchecked exception mapped to HTTP 400 Bad Request for malformed query parameters or mismatched identifiers.
 */
public class BadRequestException extends ApiException {

    public BadRequestException(String technicalMessage, String userMessage) {
        super(400, "Bad Request", technicalMessage, userMessage, List.of());
    }
}
