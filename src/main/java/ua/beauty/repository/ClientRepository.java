package ua.beauty.repository;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import ua.beauty.model.BeautyClient;

import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * Domain repository for {@link BeautyClient} records.
 * Extends {@link GenericRepository} and adds domain-specific sorting, Stream API searches,
 * and grouping methods without accessing private superclass fields directly.
 */
public class ClientRepository extends GenericRepository<BeautyClient> {

    private static final Logger log = LoggerFactory.getLogger(ClientRepository.class);

    public ClientRepository() {
        super(BeautyClient.class, BeautyClient::phone);
    }

    // -------------------------------------------------------------------------
    // Domain sorting methods
    // -------------------------------------------------------------------------

    /**
     * Returns all clients sorted alphabetically by name (case-insensitive, nulls last),
     * breaking ties by phone number.
     *
     * @return sorted unmodifiable list of clients
     */
    public List<BeautyClient> findAllSortedByName() {
        Comparator<BeautyClient> comparator = Comparator
                .comparing(BeautyClient::name, Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER))
                .thenComparing(BeautyClient::phone);
        return findAllSorted(comparator, "name ASC, phone ASC");
    }

    /**
     * Multi-level sort: orders clients from youngest to oldest (birth date descending, nulls last),
     * breaking ties alphabetically by name and then phone.
     *
     * @return sorted unmodifiable list of clients
     */
    public List<BeautyClient> findAllSortedByBirthDateDescThenName() {
        Comparator<BeautyClient> comparator = Comparator
                .comparing(BeautyClient::birthDate, Comparator.nullsLast(Comparator.reverseOrder()))
                .thenComparing(BeautyClient::name)
                .thenComparing(BeautyClient::phone);
        return findAllSorted(comparator, "birthDate DESC, name ASC");
    }

    // -------------------------------------------------------------------------
    // Stream API search methods
    // -------------------------------------------------------------------------

    /**
     * Searches for clients whose name contains the given substring (case-insensitive).
     *
     * @param query non-blank search text
     * @return matching clients sorted in natural order
     * @throws IllegalArgumentException if {@code query} is null or blank
     */
    public List<BeautyClient> findByNameContaining(String query) {
        if (query == null || query.isBlank()) {
            throw new IllegalArgumentException("Search query must not be null or blank");
        }
        String normalized = query.trim().toLowerCase(Locale.ROOT);
        List<BeautyClient> result = stream()
                .filter(client -> client.name().toLowerCase(Locale.ROOT).contains(normalized))
                .sorted()
                .toList();
        logSearchResult("name containing '" + query + "'", result.size());
        return result;
    }

    /**
     * Searches for clients whose birth date lies within {@code [from, to]} inclusive.
     *
     * @param from start date (inclusive)
     * @param to   end date (inclusive)
     * @return matching clients sorted by birth date ascending
     * @throws IllegalArgumentException if either bound is null or {@code from.isAfter(to)}
     */
    public List<BeautyClient> findByBirthDateRange(LocalDate from, LocalDate to) {
        if (from == null || to == null || from.isAfter(to)) {
            throw new IllegalArgumentException("Invalid birth date range: [" + from + ", " + to + "]");
        }
        List<BeautyClient> result = stream()
                .filter(client -> !client.birthDate().isBefore(from) && !client.birthDate().isAfter(to))
                .sorted(Comparator.comparing(BeautyClient::birthDate).thenComparing(BeautyClient::phone))
                .toList();
        logSearchResult("birthDate in [" + from + ", " + to + "]", result.size());
        return result;
    }

    /**
     * Searches for clients matching two conditions simultaneously:
     * phone starts with {@code phonePrefix} AND birth date is strictly after {@code bornAfter}.
     *
     * @param phonePrefix phone number prefix (e.g. {@code "+38067"})
     * @param bornAfter   exclusive lower bound for birth date
     * @return matching clients sorted in natural order
     * @throws IllegalArgumentException if {@code phonePrefix} is blank or {@code bornAfter} is null
     */
    public List<BeautyClient> findByPhonePrefixAndBornAfter(String phonePrefix, LocalDate bornAfter) {
        if (phonePrefix == null || phonePrefix.isBlank()) {
            throw new IllegalArgumentException("Phone prefix must not be null or blank");
        }
        if (bornAfter == null) {
            throw new IllegalArgumentException("Reference date must not be null");
        }
        String prefix = phonePrefix.trim();
        List<BeautyClient> result = stream()
                .filter(client -> client.phone().startsWith(prefix) && client.birthDate().isAfter(bornAfter))
                .sorted()
                .toList();
        logSearchResult("phone startsWith '" + prefix + "' AND bornAfter " + bornAfter, result.size());
        return result;
    }

    /**
     * Returns all distinct client birth years present in the repository, sorted ascending.
     *
     * @return sorted list of distinct birth years
     */
    public List<Integer> findDistinctBirthYears() {
        List<Integer> years = stream()
                .map(client -> client.birthDate().getYear())
                .distinct()
                .sorted()
                .toList();
        logSearchResult("distinct birth years", years.size());
        return years;
    }

    /**
     * Finds the first client in natural order whose name starts with the given prefix (case-insensitive).
     *
     * @param prefix name prefix to match
     * @return {@link Optional} containing the first match, or empty if none found
     * @throws IllegalArgumentException if {@code prefix} is null or blank
     */
    public Optional<BeautyClient> findFirstByNamePrefix(String prefix) {
        if (prefix == null || prefix.isBlank()) {
            throw new IllegalArgumentException("Name prefix must not be null or blank");
        }
        String normalized = prefix.trim().toLowerCase(Locale.ROOT);
        Optional<BeautyClient> result = stream()
                .filter(client -> client.name().toLowerCase(Locale.ROOT).startsWith(normalized))
                .sorted()
                .findFirst();
        result.ifPresentOrElse(
                found -> log.info("Search for first client with name prefix '{}': found '{}'", prefix, found.phone()),
                () -> log.warn("Search for first client with name prefix '{}': no match found", prefix)
        );
        return result;
    }

    // -------------------------------------------------------------------------
    // Grouping
    // -------------------------------------------------------------------------

    /**
     * Counts clients grouped by their year of birth.
     *
     * @return map from birth year to number of clients born in that year
     */
    public Map<Integer, Long> countByBirthYear() {
        Map<Integer, Long> counts = stream()
                .collect(Collectors.groupingBy(
                        client -> client.birthDate().getYear(),
                        Collectors.counting()));
        log.info("Counted BeautyClient items across {} birth years", counts.size());
        return counts;
    }

    // -------------------------------------------------------------------------
    // Internal logging helper
    // -------------------------------------------------------------------------

    private void logSearchResult(String criterion, int count) {
        if (count == 0) {
            log.warn("Search BeautyClient by [{}]: 0 matches found", criterion);
        } else {
            log.info("Search BeautyClient by [{}]: found {} matches", criterion, count);
        }
    }
}
