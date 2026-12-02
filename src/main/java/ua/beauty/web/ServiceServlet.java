package ua.beauty.web;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import ua.beauty.exception.BadRequestException;
import ua.beauty.exception.MethodNotAllowedException;
import ua.beauty.exception.NotFoundException;
import ua.beauty.model.BeautyService;
import ua.beauty.model.ServiceCategory;
import ua.beauty.repository.ServiceRepository;
import ua.beauty.repository.SortOrder;

import java.io.IOException;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * REST servlet mapped to {@code /api/services/*} exposing CRUD, filtering, sorting,
 * pagination, and aggregation endpoints for {@link BeautyService}.
 * Directly extends {@link HttpServlet} and holds no per-request mutable state.
 */
public class ServiceServlet extends HttpServlet {

    private static final String STATS_SEGMENT = "stats";

    private static final Set<String> COLLECTION_QUERY_PARAMS = Set.of(
            "name", "minPrice", "maxPrice", "category", "sort", "order", "limit", "offset"
    );

    private static final Map<String, Comparator<BeautyService>> SORT_COMPARATORS = Map.of(
            "code", Comparator.comparing(BeautyService::getServiceCode),
            "name", Comparator.comparing(BeautyService::getName, String.CASE_INSENSITIVE_ORDER)
                    .thenComparing(BeautyService::getServiceCode),
            "price", Comparator.comparingDouble(BeautyService::getPrice)
                    .thenComparing(BeautyService::getServiceCode),
            "duration", Comparator.comparingInt(BeautyService::getDurationMinutes)
                    .thenComparing(BeautyService::getServiceCode),
            "category", Comparator.comparing(BeautyService::getCategory)
                    .thenComparing(BeautyService::getServiceCode)
    );

    private final ServiceRepository repository;
    private final JsonSupport json;

    public ServiceServlet(ServiceRepository repository, JsonSupport json) {
        this.repository = Objects.requireNonNull(repository, "ServiceRepository must not be null");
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
        BeautyService found = repository.findByIdentity(id)
                .orElseThrow(() -> new NotFoundException(
                        "BeautyService not found: " + id,
                        "Послугу з кодом '" + id + "' не знайдено"));
        json.write(resp, HttpServletResponse.SC_OK, found);
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (RequestHelper.parseSingleSegment(req).isPresent()) {
            throw new MethodNotAllowedException(
                    "POST is not allowed on item path: " + req.getRequestURI(),
                    "Метод POST не підтримується для конкретного ресурсу");
        }
        BeautyService created = json.readValid(req, BeautyService.class);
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

        BeautyService updated = json.readValid(req, BeautyService.class);
        String bodyId = repository.identityOf(updated);
        if (!id.equals(bodyId)) {
            throw new BadRequestException(
                    "Path id '" + id + "' does not match body serviceCode '" + bodyId + "'",
                    "Код послуги в тілі запиту не збігається з ідентифікатором у шляху");
        }
        if (!repository.replace(updated)) {
            throw new NotFoundException(
                    "BeautyService not found for PUT: " + id,
                    "Послугу з кодом '" + id + "' не знайдено");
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
                    "BeautyService not found for DELETE: " + id,
                    "Послугу з кодом '" + id + "' не знайдено");
        }
        resp.setStatus(HttpServletResponse.SC_NO_CONTENT);
    }

    private void handleList(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        RequestHelper.validateAllowedParams(req, COLLECTION_QUERY_PARAMS);

        String nameQuery = req.getParameter("name");
        Double minPrice = RequestHelper.parseOptionalNonNegativeDouble(req.getParameter("minPrice"), "minPrice");
        Double maxPrice = RequestHelper.parseOptionalNonNegativeDouble(req.getParameter("maxPrice"), "maxPrice");
        ServiceCategory category = parseCategory(req.getParameter("category"));
        String sortParam = req.getParameter("sort");
        SortOrder order = RequestHelper.parseSortOrder(req.getParameter("order"));
        Integer limit = RequestHelper.parseOptionalLimit(req.getParameter("limit"));
        int offset = RequestHelper.parseOffset(req.getParameter("offset"));

        if (minPrice != null && maxPrice != null && Double.compare(minPrice, maxPrice) > 0) {
            throw new BadRequestException(
                    "minPrice (" + minPrice + ") exceeds maxPrice (" + maxPrice + ")",
                    "Параметр minPrice не може бути більшим за maxPrice");
        }

        List<BeautyService> ordered = fetchOrdered(sortParam, order);

        Set<String> allowedIds = null;
        if (nameQuery != null) {
            if (nameQuery.isBlank()) {
                throw new BadRequestException("Blank name filter", "Параметр name не може бути порожнім");
            }
            allowedIds = repository.findByNameContaining(nameQuery).stream()
                    .map(BeautyService::getServiceCode)
                    .collect(Collectors.toSet());
        }
        if (minPrice != null || maxPrice != null) {
            double low = (minPrice != null) ? minPrice : 0.0;
            double high = (maxPrice != null) ? maxPrice : Double.MAX_VALUE;
            Set<String> rangeIds = repository.findByPriceRange(low, high).stream()
                    .map(BeautyService::getServiceCode)
                    .collect(Collectors.toSet());
            allowedIds = (allowedIds == null)
                    ? rangeIds
                    : allowedIds.stream().filter(rangeIds::contains).collect(Collectors.toSet());
        }

        final Set<String> filterIds = allowedIds;
        List<BeautyService> filtered = ordered.stream()
                .filter(s -> filterIds == null || filterIds.contains(s.getServiceCode()))
                .filter(s -> category == null || s.getCategory() == category)
                .toList();

        List<BeautyService> page = RequestHelper.paginate(filtered, limit, offset);
        json.write(resp, HttpServletResponse.SC_OK, page);
    }

    private List<BeautyService> fetchOrdered(String sortParam, SortOrder order) {
        if (sortParam == null) {
            return repository.findAllSortedByIdentity(order);
        }
        Comparator<BeautyService> comparator = SORT_COMPARATORS.get(sortParam.trim());
        if (comparator == null) {
            throw new BadRequestException(
                    "Unknown sort field for services: '" + sortParam + "'",
                    "Невідоме поле сортування: '" + sortParam + "' (допустимо: "
                            + String.join(", ", SORT_COMPARATORS.keySet()) + ")");
        }
        Comparator<BeautyService> effective = (order == SortOrder.DESC) ? comparator.reversed() : comparator;
        return repository.findAllSorted(effective, sortParam + " " + order);
    }

    private ServiceCategory parseCategory(String raw) {
        if (raw == null) {
            return null;
        }
        try {
            return ServiceCategory.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new BadRequestException(
                    "Unknown service category: '" + raw + "'",
                    "Невідома категорія послуги: '" + raw + "'");
        }
    }

    private void handleStats(HttpServletResponse resp) throws IOException {
        Map<ServiceCategory, Integer> countByCategory = repository.groupByCategory().entrySet().stream()
                .collect(Collectors.toMap(Map.Entry::getKey, e -> e.getValue().size()));
        ServiceStats stats = new ServiceStats(
                repository.size(),
                repository.calculateTotalPrice(),
                repository.averagePriceByCategory(),
                countByCategory
        );
        json.write(resp, HttpServletResponse.SC_OK, stats);
    }

    /**
     * Aggregated service catalog statistics payload returned by {@code GET /api/services/stats}.
     */
    public record ServiceStats(
            int totalServices,
            double totalPrice,
            Map<ServiceCategory, Double> averagePriceByCategory,
            Map<ServiceCategory, Integer> countByCategory
    ) {
    }
}
