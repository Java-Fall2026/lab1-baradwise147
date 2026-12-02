package ua.beauty.exception;

import java.util.List;

/**
 * Unchecked exception mapped to HTTP 415 Unsupported Media Type.
 */
public class UnsupportedMediaTypeException extends ApiException {

    public UnsupportedMediaTypeException(String technicalMessage, String userMessage) {
        super(415, "Unsupported Media Type", technicalMessage, userMessage, List.of());
    }
}
