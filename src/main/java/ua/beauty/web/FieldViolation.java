package ua.beauty.web;

/**
 * Single field- or object-level validation violation returned inside {@link ApiError}.
 *
 * @param field   property name or {@code "object"} for class-level cross-field constraints
 * @param message user-facing violation description in Ukrainian
 */
public record FieldViolation(String field, String message) {
}
