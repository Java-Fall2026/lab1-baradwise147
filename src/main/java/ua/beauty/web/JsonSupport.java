package ua.beauty.web;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import ua.beauty.exception.BadRequestException;
import ua.beauty.exception.UnsupportedMediaTypeException;
import ua.beauty.exception.ValidationException;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

/**
 * Shared JSON request/response helper used by all REST servlets.
 * Verifies {@code Content-Type}, deserializes JSON bodies via a single shared {@link ObjectMapper},
 * validates entities with Jakarta Bean Validation, and serializes UTF-8 JSON responses.
 */
public class JsonSupport {

    private static final String JSON_MEDIA_TYPE = "application/json";
    private static final String JSON_CONTENT_TYPE_UTF8 = "application/json; charset=UTF-8";

    private final ObjectMapper mapper;
    private final Validator validator;

    /**
     * Creates a {@code JsonSupport} helper with shared Jackson mapper and Jakarta validator.
     *
     * @param mapper    configured Jackson {@link ObjectMapper}; must not be null
     * @param validator Jakarta Bean Validation {@link Validator}; must not be null
     */
    public JsonSupport(ObjectMapper mapper, Validator validator) {
        this.mapper = Objects.requireNonNull(mapper, "ObjectMapper must not be null");
        this.validator = Objects.requireNonNull(validator, "Validator must not be null");
    }

    /**
     * Validates {@code Content-Type: application/json}, deserializes the request body into {@code type},
     * and validates the resulting object against all Jakarta Validation constraints.
     *
     * @param request incoming HTTP request
     * @param type    target entity class
     * @param <T>     target entity type
     * @return deserialized and validated object
     * @throws IOException                   if reading or JSON parsing fails (handled by {@link ErrorHandlingFilter})
     * @throws UnsupportedMediaTypeException if {@code Content-Type} is not {@code application/json}
     * @throws BadRequestException           if the parsed JSON body is null
     * @throws ValidationException           if one or more validation constraints fail
     */
    public <T> T readValid(HttpServletRequest request, Class<T> type) throws IOException {
        requireJsonContentType(request);
        T value = mapper.readValue(request.getInputStream(), type);
        if (value == null) {
            throw new BadRequestException("Request JSON body resolved to null", "Тіло запиту не може бути порожнім");
        }

        Set<ConstraintViolation<T>> violations = validator.validate(value);
        if (!violations.isEmpty()) {
            List<FieldViolation> fieldViolations = violations.stream()
                    .sorted(Comparator.comparing((ConstraintViolation<T> v) -> v.getPropertyPath().toString())
                            .thenComparing(ConstraintViolation::getMessage))
                    .map(this::toFieldViolation)
                    .toList();
            throw new ValidationException(
                    "Validation failed for " + type.getSimpleName() + " with " + fieldViolations.size() + " violation(s)",
                    fieldViolations);
        }
        return value;
    }

    /**
     * Writes the given object as UTF-8 JSON with the specified HTTP status code.
     *
     * @param response outgoing HTTP response
     * @param status   HTTP status code
     * @param body     serializable response payload
     * @param <T>      payload type
     * @throws IOException if writing JSON fails
     */
    public <T> void write(HttpServletResponse response, int status, T body) throws IOException {
        response.setStatus(status);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setContentType(JSON_CONTENT_TYPE_UTF8);
        mapper.writeValue(response.getOutputStream(), body);
    }

    private void requireJsonContentType(HttpServletRequest request) {
        String contentType = request.getContentType();
        if (contentType == null || contentType.isBlank()) {
            throw new UnsupportedMediaTypeException(
                    "Missing Content-Type header; expected application/json",
                    "Очікується заголовок Content-Type: application/json");
        }
        String mediaType = contentType.split(";", 2)[0].trim().toLowerCase(Locale.ROOT);
        if (!JSON_MEDIA_TYPE.equals(mediaType)) {
            throw new UnsupportedMediaTypeException(
                    "Unsupported Content-Type '" + contentType + "'; expected application/json",
                    "Непідтримуваний тип вмісту. Використовуйте application/json");
        }
    }

    private <T> FieldViolation toFieldViolation(ConstraintViolation<T> violation) {
        String propertyPath = violation.getPropertyPath().toString();
        String field = propertyPath.isBlank() ? "object" : propertyPath;
        return new FieldViolation(field, violation.getMessage());
    }
}
