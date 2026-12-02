package ua.beauty.web;

import java.util.List;

/**
 * Unified JSON error payload returned for all 4xx and 5xx HTTP responses.
 *
 * @param status     HTTP status code (e.g. 400, 404, 405, 409, 415, 500)
 * @param error      standard English HTTP status phrase (e.g. {@code "Bad Request"}, {@code "Conflict"})
 * @param message    user-facing error message in Ukrainian
 * @param path       request URI path that caused the error
 * @param violations list of validation violations (empty for non-validation errors)
 */
public record ApiError(
        int status,
        String error,
        String message,
        String path,
        List<FieldViolation> violations
) {
    public ApiError {
        violations = (violations == null) ? List.of() : List.copyOf(violations);
    }

    public static ApiError of(int status, String error, String message, String path) {
        return new ApiError(status, error, message, path, List.of());
    }
}
