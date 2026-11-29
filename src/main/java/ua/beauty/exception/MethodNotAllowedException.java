package ua.beauty.exception;

import java.util.List;

/**
 * Unchecked exception mapped to HTTP 405 Method Not Allowed.
 */
public class MethodNotAllowedException extends ApiException {

    public MethodNotAllowedException(String technicalMessage, String userMessage) {
        super(405, "Method Not Allowed", technicalMessage, userMessage, List.of());
    }
}
