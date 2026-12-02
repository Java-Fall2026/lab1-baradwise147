package ua.beauty.web;

import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;

/**
 * Outermost servlet filter that logs every HTTP request in a single line:
 * method, full path with query string, final response status, and duration in milliseconds.
 *
 * <p>Log level is chosen by HTTP status class: 2xx/3xx -> INFO, 4xx -> WARN, 5xx -> ERROR.</p>
 */
public class RequestLoggingFilter implements Filter {

    private static final Logger log = LoggerFactory.getLogger(RequestLoggingFilter.class);

    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        HttpServletRequest httpRequest = (HttpServletRequest) request;
        HttpServletResponse httpResponse = (HttpServletResponse) response;

        long startNanos = System.nanoTime();
        try {
            chain.doFilter(request, response);
        } finally {
            long durationMs = (System.nanoTime() - startNanos) / 1_000_000L;
            int status = httpResponse.getStatus();
            String method = httpRequest.getMethod();
            String query = httpRequest.getQueryString();
            String fullPath = (query == null || query.isBlank())
                    ? httpRequest.getRequestURI()
                    : httpRequest.getRequestURI() + "?" + query;

            if (status >= 500) {
                log.error("{} {} -> {} ({} ms)", method, fullPath, status, durationMs);
            } else if (status >= 400) {
                log.warn("{} {} -> {} ({} ms)", method, fullPath, status, durationMs);
            } else {
                log.info("{} {} -> {} ({} ms)", method, fullPath, status, durationMs);
            }
        }
    }
}
