package ua.beauty.web;

import com.fasterxml.jackson.core.JsonProcessingException;
import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import ua.beauty.exception.ApiException;
import ua.beauty.exception.DuplicateIdentityException;

import java.io.IOException;
import java.util.Objects;

/**
 * Central servlet filter translating exceptions thrown by servlets or {@link JsonSupport}
 * into unified JSON {@link ApiError} responses with appropriate HTTP status codes.
 *
 * <p>Unexpected exceptions produce HTTP 500 with a generic Ukrainian message (no stack trace
 * or internal details leaked to clients), while the full stack trace is logged once at ERROR level.</p>
 */
public class ErrorHandlingFilter implements Filter {

    private static final Logger log = LoggerFactory.getLogger(ErrorHandlingFilter.class);

    private final JsonSupport json;

    public ErrorHandlingFilter(JsonSupport json) {
        this.json = Objects.requireNonNull(json, "JsonSupport must not be null");
    }

    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        HttpServletRequest httpRequest = (HttpServletRequest) request;
        HttpServletResponse httpResponse = (HttpServletResponse) response;
        String path = httpRequest.getRequestURI();

        try {
            chain.doFilter(request, response);
        } catch (ServletException se) {
            Throwable cause = (se.getRootCause() != null) ? se.getRootCause() : se;
            handleException(httpRequest, httpResponse, path, cause);
        } catch (Throwable t) {
            handleException(httpRequest, httpResponse, path, t);
        }
    }

    private void handleException(HttpServletRequest req, HttpServletResponse resp, String path, Throwable throwable)
            throws IOException {
        if (resp.isCommitted()) {
            log.error("Response already committed while handling exception on {} {}",
                    req.getMethod(), path, throwable);
            return;
        }

        ApiError error;
        if (throwable instanceof ApiException apiEx) {
            error = new ApiError(
                    apiEx.getStatus(),
                    apiEx.getError(),
                    apiEx.getUserMessage(),
                    path,
                    apiEx.getViolations()
            );
        } else if (throwable instanceof DuplicateIdentityException) {
            error = ApiError.of(
                    HttpServletResponse.SC_CONFLICT,
                    "Conflict",
                    "Об'єкт із таким ідентифікатором уже існує",
                    path
            );
        } else if (throwable instanceof JsonProcessingException) {
            error = ApiError.of(
                    HttpServletResponse.SC_BAD_REQUEST,
                    "Bad Request",
                    "Некоректний формат або структура JSON у тілі запиту",
                    path
            );
        } else if (throwable instanceof IllegalArgumentException) {
            error = ApiError.of(
                    HttpServletResponse.SC_BAD_REQUEST,
                    "Bad Request",
                    "Некоректні дані або параметри запиту",
                    path
            );
        } else {
            log.error("Unexpected server error on {} {}", req.getMethod(), path, throwable);
            error = ApiError.of(
                    HttpServletResponse.SC_INTERNAL_SERVER_ERROR,
                    "Internal Server Error",
                    "Внутрішня помилка сервера",
                    path
            );
        }

        json.write(resp, error.status(), error);
    }
}
