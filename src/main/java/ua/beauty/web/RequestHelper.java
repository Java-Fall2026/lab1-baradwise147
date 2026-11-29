package ua.beauty.web;

import jakarta.servlet.http.HttpServletRequest;
import ua.beauty.exception.BadRequestException;
import ua.beauty.exception.NotFoundException;
import ua.beauty.repository.SortOrder;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

/**
 * Stateless helper for path parsing, URL segment encoding, strict query parameter validation,
 * and pagination shared by domain servlets without inheritance coupling.
 */
public final class RequestHelper {

    private RequestHelper() {
    }

    /**
     * Parses the servlet {@code pathInfo} into either an empty optional (collection endpoint)
     * or a single item identifier segment. Nested paths like {@code /id/extra} throw 404.
     *
     * @param request incoming HTTP request
     * @return empty for collection route, or single path segment
     * @throws NotFoundException if the path contains extra segments
     */
    public static Optional<String> parseSingleSegment(HttpServletRequest request) {
        String pathInfo = request.getPathInfo();
        if (pathInfo == null || pathInfo.isEmpty() || "/".equals(pathInfo)) {
            return Optional.empty();
        }
        String trimmed = pathInfo.startsWith("/") ? pathInfo.substring(1) : pathInfo;
        if (trimmed.isEmpty() || trimmed.contains("/")) {
            throw new NotFoundException(
                    "Unmatched nested path: " + request.getRequestURI(),
                    "Ресурс за вказаним шляхом не знайдено");
        }
        return Optional.of(trimmed);
    }

    /**
     * Percent-encodes a single URI path segment using UTF-8 (spaces as {@code %20}, {@code +} as {@code %2B}).
     *
     * @param segment raw identity string
     * @return RFC 3986 safe path segment
     */
    public static String encodePathSegment(String segment) {
        return URLEncoder.encode(segment, StandardCharsets.UTF_8).replace("+", "%20");
    }

    /**
     * Rejects any query parameter not present in {@code allowedParams} with HTTP 400.
     *
     * @param request       incoming HTTP request
     * @param allowedParams set of permitted query parameter names
     * @throws BadRequestException if an unknown query parameter is supplied
     */
    public static void validateAllowedParams(HttpServletRequest request, Set<String> allowedParams) {
        for (String param : request.getParameterMap().keySet()) {
            if (!allowedParams.contains(param)) {
                throw new BadRequestException(
                        "Unknown query parameter: '" + param + "'",
                        "Невідомий параметр запиту: " + param);
            }
        }
    }

    /**
     * Parses the {@code order} query parameter into a {@link SortOrder} (defaults to {@link SortOrder#ASC}).
     *
     * @param raw raw query parameter value (may be null)
     * @return parsed {@link SortOrder}
     * @throws BadRequestException if the value is neither ASC nor DESC
     */
    public static SortOrder parseSortOrder(String raw) {
        if (raw == null) {
            return SortOrder.ASC;
        }
        String normalized = raw.trim().toUpperCase(Locale.ROOT);
        return switch (normalized) {
            case "ASC" -> SortOrder.ASC;
            case "DESC" -> SortOrder.DESC;
            default -> throw new BadRequestException(
                    "Invalid sort order: '" + raw + "'",
                    "Некоректне значення параметра order: '" + raw + "' (допустимо: ASC або DESC)");
        };
    }

    /**
     * Parses an optional positive integer {@code limit} parameter.
     *
     * @param raw raw query parameter value (may be null)
     * @return positive integer limit or {@code null} when absent
     * @throws BadRequestException if not a valid positive integer
     */
    public static Integer parseOptionalLimit(String raw) {
        if (raw == null) {
            return null;
        }
        try {
            int limit = Integer.parseInt(raw.trim());
            if (limit <= 0) {
                throw new BadRequestException(
                        "limit must be positive, got: " + limit,
                        "Параметр limit має бути додатним цілим числом");
            }
            return limit;
        } catch (NumberFormatException e) {
            throw new BadRequestException(
                    "Invalid integer for limit: '" + raw + "'",
                    "Параметр limit має бути цілим числом");
        }
    }

    /**
     * Parses a non-negative integer {@code offset} parameter (defaults to {@code 0}).
     *
     * @param raw raw query parameter value (may be null)
     * @return non-negative offset
     * @throws BadRequestException if negative or not a valid integer
     */
    public static int parseOffset(String raw) {
        if (raw == null) {
            return 0;
        }
        try {
            int offset = Integer.parseInt(raw.trim());
            if (offset < 0) {
                throw new BadRequestException(
                        "offset must be non-negative, got: " + offset,
                        "Параметр offset має бути невід'ємним цілим числом");
            }
            return offset;
        } catch (NumberFormatException e) {
            throw new BadRequestException(
                    "Invalid integer for offset: '" + raw + "'",
                    "Параметр offset має бути цілим числом");
        }
    }

    /**
     * Parses an optional non-negative floating-point query parameter.
     *
     * @param raw       raw query parameter value (may be null)
     * @param paramName parameter name for error reporting
     * @return parsed double or {@code null} when absent
     * @throws BadRequestException if malformed or negative
     */
    public static Double parseOptionalNonNegativeDouble(String raw, String paramName) {
        if (raw == null) {
            return null;
        }
        try {
            double value = Double.parseDouble(raw.trim());
            if (Double.isNaN(value) || Double.isInfinite(value) || value < 0.0) {
                throw new BadRequestException(
                        paramName + " must be a non-negative finite number, got: " + raw,
                        "Параметр " + paramName + " має бути невід'ємним числом");
            }
            return value;
        } catch (NumberFormatException e) {
            throw new BadRequestException(
                    "Invalid number for " + paramName + ": '" + raw + "'",
                    "Параметр " + paramName + " має бути коректним числом");
        }
    }

    /**
     * Parses an optional ISO-8601 {@link LocalDate} query parameter ({@code YYYY-MM-DD}).
     *
     * @param raw       raw query parameter value (may be null)
     * @param paramName parameter name for error reporting
     * @return parsed {@link LocalDate} or {@code null} when absent
     * @throws BadRequestException if date format is invalid
     */
    public static LocalDate parseOptionalDate(String raw, String paramName) {
        if (raw == null) {
            return null;
        }
        try {
            return LocalDate.parse(raw.trim());
        } catch (DateTimeParseException e) {
            throw new BadRequestException(
                    "Invalid ISO date for " + paramName + ": '" + raw + "'",
                    "Параметр " + paramName + " має бути датою у форматі YYYY-MM-DD");
        }
    }

    /**
     * Applies offset and optional limit pagination using Stream API.
     *
     * @param items  ordered source list
     * @param limit  maximum elements to return (nullable)
     * @param offset number of leading elements to skip
     * @param <T>    element type
     * @return paginated list
     */
    public static <T> List<T> paginate(List<T> items, Integer limit, int offset) {
        Stream<T> stream = items.stream().skip(offset);
        if (limit != null) {
            stream = stream.limit(limit);
        }
        return stream.toList();
    }
}
