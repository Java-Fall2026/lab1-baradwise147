package ua.beauty.web;

import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import ua.beauty.exception.NotFoundException;

/**
 * Fallback servlet mapped to {@code /} so any unknown path (e.g. {@code /api/unknown})
 * throws {@link NotFoundException} and is rendered as JSON {@link ApiError} by {@link ErrorHandlingFilter}
 * rather than Jetty's default HTML error page.
 */
public class NotFoundServlet extends HttpServlet {

    @Override
    protected void service(HttpServletRequest req, HttpServletResponse resp) {
        throw new NotFoundException(
                "No endpoint found for " + req.getMethod() + " " + req.getRequestURI(),
                "Запитуваний маршрут не знайдено");
    }
}
