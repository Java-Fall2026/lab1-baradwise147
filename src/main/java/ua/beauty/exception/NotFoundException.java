package ua.beauty.exception;

import java.util.List;

/**
 * Unchecked exception mapped to HTTP 404 Not Found.
 */
public class NotFoundException extends ApiException {

    public NotFoundException(String technicalMessage, String userMessage) {
        super(404, "Not Found", technicalMessage, userMessage, List.of());
    }
}
