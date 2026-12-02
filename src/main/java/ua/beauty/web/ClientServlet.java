package ua.beauty.web;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import ua.beauty.exception.BadRequestException;
import ua.beauty.exception.MethodNotAllowedException;
import ua.beauty.exception.NotFoundException;
import ua.beauty.model.BeautyClient;
import ua.beauty.repository.ClientRepository;
import ua.beauty.repository.SortOrder;

import java.io.IOException;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * REST servlet mapped to {@code /api/clients/*} exposing CRUD, filtering, sorting,
 * pagination, and aggregation endpoints for {@link BeautyClient}.
 * Directly extends {@link HttpServlet} and holds no per-request mutable state.
 */
public class ClientServlet extends HttpServlet {

    private static final String STATS_SEGMENT = "stats";

    private static final Set<String> COLLECTION_QUERY_PARAMS = Set.of(
            "name", "bornFrom", "bornTo", "sort", "order", "limit", "offset"
    );

    private static final Map<String, Comparator<BeautyClient>> SORT_COMPARATORS = Map.of(
            "phone", Comparator.comparing(BeautyClient::phone),
            "name", Comparator.comparing(BeautyClient::name, String.CASE_INSENSITIVE_ORDER)
                    .thenComparing(BeautyClient::phone),
            "birthDate", Comparator.comparing(BeautyClient::birthDate)
                    .thenComparing(BeautyClient::phone)
    );

    private final ClientRepository repository;
    private final JsonSupport json;

    public ClientServlet(ClientRepository repository, JsonSupport json) {
        this.repository = Objects.requireNonNull(repository, "ClientRepository must not be null");
        this.json = Objects.requireNonNull(json, "JsonSupport must not be null");
    }

    @Override
    protected void service(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        switch (req.getMethod()) {
            case "GET" -> doGet(req, resp);
            case "POST" -> doPost(req, resp);
            case "PUT" -> doPut(req, resp);
            case "DELETE" -> doDelete(req, resp);
            default -> throw new MethodNotAllowedException(
                    "HTTP method " + req.getMethod() + " is not allowed on " + req.getRequestURI(),
                    "Метод " + req.getMethod() + " не підтримується для цього маршруту");
        }
    }

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        Optional<String> segment = RequestHelper.parseSingleSegment(req);
        if (segment.isEmpty()) {
            handleList(req, resp);
            return;
        }
        String id = segment.get();
        if (STATS_SEGMENT.equals(id)) {
            RequestHelper.validateAllowedParams(req, Set.of());
            handleStats(resp);
            return;
        }
        RequestHelper.validateAllowedParams(req, Set.of());
        BeautyClient found = repository.findByIdentity(id)
                .orElseThrow(() -> new NotFoundException(
                        "BeautyClient not found: " + id,
                        "Клієнта з номером '" + id + "' не знайдено"));
        json.write(resp, HttpServletResponse.SC_OK, found);
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (RequestHelper.parseSingleSegment(req).isPresent()) {
            throw new MethodNotAllowedException(
                    "POST is not allowed on item path: " + req.getRequestURI(),
                    "Метод POST не підтримується для конкретного ресурсу");
        }
        BeautyClient created = json.readValid(req, BeautyClient.class);
        repository.add(created);

        String id = repository.identityOf(created);
        resp.setHeader("Location", req.getServletPath() + "/" + RequestHelper.encodePathSegment(id));
        json.write(resp, HttpServletResponse.SC_CREATED, created);
    }

    @Override
    protected void doPut(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        String id = RequestHelper.parseSingleSegment(req)
                .orElseThrow(() -> new MethodNotAllowedException(
                        "PUT is not allowed on collection path: " + req.getRequestURI(),
                        "Метод PUT вимагає ідентифікатор ресурсу в шляху"));
        if (STATS_SEGMENT.equals(id)) {
            throw new MethodNotAllowedException(
                    "PUT is not allowed on stats endpoint",
                    "Метод PUT не підтримується для маршруту статистики");
        }

        BeautyClient updated = json.readValid(req, BeautyClient.class);
        String bodyId = repository.identityOf(updated);
        if (!id.equals(bodyId)) {
            throw new BadRequestException(
                    "Path id '" + id + "' does not match body phone '" + bodyId + "'",
                    "Номер телефону в тілі запиту не збігається з ідентифікатором у шляху");
        }
        if (!repository.replace(updated)) {
            throw new NotFoundException(
                    "BeautyClient not found for PUT: " + id,
                    "Клієнта з номером '" + id + "' не знайдено");
        }
        json.write(resp, HttpServletResponse.SC_OK, updated);
    }

    @Override
    protected void doDelete(HttpServletRequest req, HttpServletResponse resp) {
        String id = RequestHelper.parseSingleSegment(req)
                .orElseThrow(() -> new MethodNotAllowedException(
                        "DELETE is not allowed on collection path: " + req.getRequestURI(),
                        "Метод DELETE вимагає ідентифікатор ресурсу в шляху"));
        if (STATS_SEGMENT.equals(id)) {
            throw new MethodNotAllowedException(
                    "DELETE is not allowed on stats endpoint",
                    "Метод DELETE не підтримується для маршруту статистики");
        }
        if (!repository.removeByIdentity(id)) {
            throw new NotFoundException(
                    "BeautyClient not found for DELETE: " + id,
                    "Клієнта з номером '" + id + "' не знайдено");
        }
        resp.setStatus(HttpServletResponse.SC_NO_CONTENT);
    }

    private void handleList(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        RequestHelper.validateAllowedParams(req, COLLECTION_QUERY_PARAMS);

        String nameQuery = req.getParameter("name");
        LocalDate bornFrom = RequestHelper.parseOptionalDate(req.getParameter("bornFrom"), "bornFrom");
        LocalDate bornTo = RequestHelper.parseOptionalDate(req.getParameter("bornTo"), "bornTo");
        String sortParam = req.getParameter("sort");
        SortOrder order = RequestHelper.parseSortOrder(req.getParameter("order"));
        Integer limit = RequestHelper.parseOptionalLimit(req.getParameter("limit"));
        int offset = RequestHelper.parseOffset(req.getParameter("offset"));

        if (bornFrom != null && bornTo != null && bornFrom.isAfter(bornTo)) {
            throw new BadRequestException(
                    "bornFrom (" + bornFrom + ") is after bornTo (" + bornTo + ")",
                    "Параметр bornFrom не може бути пізнішим за bornTo");
        }

        List<BeautyClient> ordered = fetchOrdered(sortParam, order);

        Set<String> allowedIds = null;
        if (nameQuery != null) {
            if (nameQuery.isBlank()) {
                throw new BadRequestException("Blank name filter", "Параметр name не може бути порожнім");
            }
            allowedIds = repository.findByNameContaining(nameQuery).stream()
                    .map(BeautyClient::phone)
                    .collect(Collectors.toSet());
        }
        if (bornFrom != null || bornTo != null) {
            LocalDate from = (bornFrom != null) ? bornFrom : LocalDate.of(1900, 1, 1);
            LocalDate to = (bornTo != null) ? bornTo : LocalDate.now();
            Set<String> rangeIds = repository.findByBirthDateRange(from, to).stream()
                    .map(BeautyClient::phone)
                    .collect(Collectors.toSet());
            allowedIds = (allowedIds == null)
                    ? rangeIds
                    : allowedIds.stream().filter(rangeIds::contains).collect(Collectors.toSet());
        }

        final Set<String> filterIds = allowedIds;
        List<BeautyClient> filtered = ordered.stream()
                .filter(c -> filterIds == null || filterIds.contains(c.phone()))
                .toList();

        List<BeautyClient> page = RequestHelper.paginate(filtered, limit, offset);
        json.write(resp, HttpServletResponse.SC_OK, page);
    }

    private List<BeautyClient> fetchOrdered(String sortParam, SortOrder order) {
        if (sortParam == null) {
            return repository.findAllSortedByIdentity(order);
        }
        Comparator<BeautyClient> comparator = SORT_COMPARATORS.get(sortParam.trim());
        if (comparator == null) {
            throw new BadRequestException(
                    "Unknown sort field for clients: '" + sortParam + "'",
                    "Невідоме поле сортування: '" + sortParam + "' (допустимо: "
                            + String.join(", ", SORT_COMPARATORS.keySet()) + ")");
        }
        Comparator<BeautyClient> effective = (order == SortOrder.DESC) ? comparator.reversed() : comparator;
        return repository.findAllSorted(effective, sortParam + " " + order);
    }

    private void handleStats(HttpServletResponse resp) throws IOException {
        ClientStats stats = new ClientStats(
                repository.size(),
                repository.countByBirthYear(),
                repository.findDistinctBirthYears()
        );
        json.write(resp, HttpServletResponse.SC_OK, stats);
    }

    /**
     * Aggregated client statistics payload returned by {@code GET /api/clients/stats}.
     */
    public record ClientStats(
            int totalClients,
            Map<Integer, Long> countByBirthYear,
            List<Integer> distinctBirthYears
    ) {
    }
}
