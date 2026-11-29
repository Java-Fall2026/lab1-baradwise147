package ua.beauty.repository;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import ua.beauty.model.BeautyService;
import ua.beauty.model.ServiceCategory;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * Domain repository for {@link BeautyService} entities.
 * Extends {@link GenericRepository} and adds domain-specific sorting, Stream API searches,
 * grouping, and aggregation methods without accessing private superclass fields directly.
 */
public class ServiceRepository extends GenericRepository<BeautyService> {

    private static final Logger log = LoggerFactory.getLogger(ServiceRepository.class);

    public ServiceRepository() {
        super(BeautyService.class, BeautyService::getServiceCode);
    }

    // -------------------------------------------------------------------------
    // Domain sorting methods
    // -------------------------------------------------------------------------

    /**
     * Returns all services sorted by price ascending using {@link Double#compare},
     * breaking ties by service code.
     *
     * @return sorted unmodifiable list of services
     */
    public List<BeautyService> findAllSortedByPrice() {
        Comparator<BeautyService> byPrice = (a, b) -> Double.compare(a.getPrice(), b.getPrice());
        return findAllSorted(byPrice.thenComparing(BeautyService::getServiceCode), "price ASC");
    }

    /**
     * Multi-level sort: orders services by category ascending, then by price descending,
     * and finally by service code ascending.
     *
     * @return sorted unmodifiable list of services
     */
    public List<BeautyService> findAllSortedByCategoryAndPriceDesc() {
        Comparator<BeautyService> comparator = Comparator
                .comparing(BeautyService::getCategory)
                .thenComparing(Comparator.comparingDouble(BeautyService::getPrice).reversed())
                .thenComparing(BeautyService::getServiceCode);
        return findAllSorted(comparator, "category ASC, price DESC, code ASC");
    }

    /**
     * Multi-level sort: orders services by duration ascending, then by name (case-insensitive, nulls last).
     *
     * @return sorted unmodifiable list of services
     */
    public List<BeautyService> findAllSortedByDurationThenName() {
        Comparator<BeautyService> comparator = Comparator
                .comparingInt(BeautyService::getDurationMinutes)
                .thenComparing(BeautyService::getName, Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER));
        return findAllSorted(comparator, "duration ASC, name ASC");
    }

    // -------------------------------------------------------------------------
    // Stream API search methods
    // -------------------------------------------------------------------------

    /**
     * Searches for services whose name contains the given substring (case-insensitive).
     *
     * @param query non-blank search substring
     * @return matching services sorted in natural order
     * @throws IllegalArgumentException if {@code query} is null or blank
     */
    public List<BeautyService> findByNameContaining(String query) {
        if (query == null || query.isBlank()) {
            throw new IllegalArgumentException("Search query must not be null or blank");
        }
        String normalized = query.trim().toLowerCase(Locale.ROOT);
        List<BeautyService> result = stream()
                .filter(service -> service.getName().toLowerCase(Locale.ROOT).contains(normalized))
                .sorted()
                .toList();
        logSearchResult("name containing '" + query + "'", result.size());
        return result;
    }

    /**
     * Searches for services whose price lies within {@code [minPrice, maxPrice]} inclusive.
     *
     * @param minPrice lower bound (inclusive)
     * @param maxPrice upper bound (inclusive)
     * @return matching services sorted by price ascending
     * @throws IllegalArgumentException if {@code minPrice > maxPrice} or negative
     */
    public List<BeautyService> findByPriceRange(double minPrice, double maxPrice) {
        if (minPrice < 0 || maxPrice < 0 || Double.compare(minPrice, maxPrice) > 0) {
            throw new IllegalArgumentException(
                    "Invalid price range: [" + minPrice + ", " + maxPrice + "]");
        }
        List<BeautyService> result = stream()
                .filter(service -> Double.compare(service.getPrice(), minPrice) >= 0
                        && Double.compare(service.getPrice(), maxPrice) <= 0)
                .sorted(Comparator.comparingDouble(BeautyService::getPrice)
                        .thenComparing(BeautyService::getServiceCode))
                .toList();
        logSearchResult("price in [" + minPrice + ", " + maxPrice + "]", result.size());
        return result;
    }

    /**
     * Searches for services matching two conditions simultaneously:
     * exact category and duration not exceeding {@code maxDurationMinutes}.
     *
     * @param category           required service category
     * @param maxDurationMinutes maximum allowed duration in minutes (inclusive)
     * @return matching services sorted in natural order
     * @throws IllegalArgumentException if {@code category} is null or {@code maxDurationMinutes <= 0}
     */
    public List<BeautyService> findByCategoryAndMaxDuration(ServiceCategory category, int maxDurationMinutes) {
        if (category == null) {
            throw new IllegalArgumentException("Category must not be null");
        }
        if (maxDurationMinutes <= 0) {
            throw new IllegalArgumentException("Max duration must be positive, got: " + maxDurationMinutes);
        }
        List<BeautyService> result = stream()
                .filter(service -> service.getCategory() == category
                        && service.getDurationMinutes() <= maxDurationMinutes)
                .sorted()
                .toList();
        logSearchResult("category=" + category + " AND duration<=" + maxDurationMinutes, result.size());
        return result;
    }

    /**
     * Returns all distinct service categories present in the repository, sorted naturally.
     *
     * @return sorted list of distinct categories
     */
    public List<ServiceCategory> findDistinctCategories() {
        List<ServiceCategory> result = stream()
                .map(BeautyService::getCategory)
                .distinct()
                .sorted()
                .toList();
        logSearchResult("distinct categories", result.size());
        return result;
    }

    /**
     * Returns up to {@code count} most expensive services ordered by price descending.
     *
     * @param count maximum number of services to return; must be positive
     * @return top expensive services
     * @throws IllegalArgumentException if {@code count <= 0}
     */
    public List<BeautyService> findTopExpensive(int count) {
        if (count <= 0) {
            throw new IllegalArgumentException("Limit count must be positive, got: " + count);
        }
        List<BeautyService> result = stream()
                .sorted(Comparator.comparingDouble(BeautyService::getPrice).reversed()
                        .thenComparing(BeautyService::getServiceCode))
                .limit(count)
                .toList();
        logSearchResult("top " + count + " expensive services", result.size());
        return result;
    }

    /**
     * Finds the cheapest service within the given category using {@code findFirst()}.
     *
     * @param category category to search in
     * @return {@link Optional} containing the cheapest matching service, or empty if none exist
     * @throws IllegalArgumentException if {@code category} is null
     */
    public Optional<BeautyService> findCheapestInCategory(ServiceCategory category) {
        if (category == null) {
            throw new IllegalArgumentException("Category must not be null");
        }
        Optional<BeautyService> result = stream()
                .filter(service -> service.getCategory() == category)
                .sorted(Comparator.comparingDouble(BeautyService::getPrice)
                        .thenComparing(BeautyService::getServiceCode))
                .findFirst();
        result.ifPresentOrElse(
                found -> log.info("Search for cheapest service in {}: found '{}'", category, found.getServiceCode()),
                () -> log.warn("Search for cheapest service in {}: no matching service found", category)
        );
        return result;
    }

    // -------------------------------------------------------------------------
    // Grouping and aggregation
    // -------------------------------------------------------------------------

    /**
     * Groups all stored services by their {@link ServiceCategory}.
     *
     * @return map from category to list of services in that category
     */
    public Map<ServiceCategory, List<BeautyService>> groupByCategory() {
        Map<ServiceCategory, List<BeautyService>> grouped = stream()
                .collect(Collectors.groupingBy(BeautyService::getCategory));
        log.info("Grouped BeautyService items into {} categories", grouped.size());
        return grouped;
    }

    /**
     * Computes the average service price for each {@link ServiceCategory}.
     *
     * @return map from category to average price
     */
    public Map<ServiceCategory, Double> averagePriceByCategory() {
        Map<ServiceCategory, Double> averages = stream()
                .collect(Collectors.groupingBy(
                        BeautyService::getCategory,
                        Collectors.averagingDouble(BeautyService::getPrice)));
        log.info("Calculated average price for {} service categories", averages.size());
        return averages;
    }

    /**
     * Reduces all stored services to the total sum of their prices.
     * Returns {@code 0.0} when the repository is empty.
     *
     * @return sum of prices of all services
     */
    public double calculateTotalPrice() {
        double total = stream()
                .mapToDouble(BeautyService::getPrice)
                .sum();
        log.info("Calculated total catalog price across {} services: {}", size(), total);
        return total;
    }

    // -------------------------------------------------------------------------
    // Internal logging helper
    // -------------------------------------------------------------------------

    private void logSearchResult(String criterion, int count) {
        if (count == 0) {
            log.warn("Search BeautyService by [{}]: 0 matches found", criterion);
        } else {
            log.info("Search BeautyService by [{}]: found {} matches", criterion, count);
        }
    }
}
