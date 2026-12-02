package ua.beauty.repository;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import ua.beauty.exception.DuplicateIdentityException;

import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Stream;

/**
 * Thread-safe generic in-memory repository backed by a {@link ConcurrentHashMap}.
 *
 * <p>Uses atomic map operations ({@link ConcurrentHashMap#putIfAbsent},
 * {@link ConcurrentHashMap#replace(Object, Object)}, {@link ConcurrentHashMap#remove(Object)})
 * so concurrent HTTP requests cannot race between checking key existence and writing.</p>
 *
 * <p>The repository does not require any shared base class or interface from the stored
 * entities — uniqueness is enforced solely through the private {@link IdentityExtractor}.</p>
 *
 * @param <T> the type of items stored in this repository
 */
public class GenericRepository<T> {

    private static final Logger log = LoggerFactory.getLogger(GenericRepository.class);

    /** Thread-safe backing store: identity -> item. */
    private final Map<String, T> store = new ConcurrentHashMap<>();

    private final Class<T> type;
    private final IdentityExtractor<T> extractor;

    /**
     * Creates a new repository for items of the given type.
     *
     * @param type      runtime class of the stored items; used in exception messages
     * @param extractor extractor that maps an item to its unique identity string
     */
    public GenericRepository(Class<T> type, IdentityExtractor<T> extractor) {
        if (type == null || extractor == null) {
            throw new IllegalArgumentException("Type and extractor must not be null");
        }
        this.type = type;
        this.extractor = extractor;
    }

    /**
     * Extracts and validates the unique identity of the given item without exposing
     * the private {@link IdentityExtractor} field.
     *
     * @param item item whose identity should be extracted
     * @return non-blank identity string
     * @throws IllegalArgumentException if {@code item} is null or its identity is blank
     */
    public String identityOf(T item) {
        return extractIdentity(item);
    }

    /**
     * Atomically adds an item to the repository if its identity is not already present.
     *
     * @param item item to add; must not be null and must have a non-blank identity
     * @throws IllegalArgumentException   if {@code item} is null or its identity is blank
     * @throws DuplicateIdentityException if an item with the same identity already exists
     */
    public void add(T item) {
        String identity = extractIdentity(item);
        if (store.putIfAbsent(identity, item) != null) {
            throw new DuplicateIdentityException(identity, type.getSimpleName());
        }
        log.info("Added {} with identity '{}'", type.getSimpleName(), identity);
    }

    /**
     * Atomically adds an item only if no item with the same identity already exists.
     *
     * @param item item to add
     * @return {@code true} if the item was added, {@code false} if a duplicate was found
     * @throws IllegalArgumentException if {@code item} is null or its identity is blank
     */
    public boolean addIfAbsent(T item) {
        String identity = extractIdentity(item);
        if (store.putIfAbsent(identity, item) != null) {
            log.warn("Skipped duplicate {} with identity '{}'", type.getSimpleName(), identity);
            return false;
        }
        log.info("Added {} with identity '{}'", type.getSimpleName(), identity);
        return true;
    }

    /**
     * Atomically replaces an existing item with the same identity.
     * If no item with that identity exists, nothing is added and {@code false} is returned.
     *
     * @param item replacement item; must not be null and must have a non-blank identity
     * @return {@code true} if an existing item was replaced, {@code false} if absent
     * @throws IllegalArgumentException if {@code item} is null or its identity is blank
     */
    public boolean replace(T item) {
        String identity = extractIdentity(item);
        if (store.replace(identity, item) != null) {
            log.info("Replaced {} with identity '{}'", type.getSimpleName(), identity);
            return true;
        }
        log.warn("Cannot replace: no {} found with identity '{}'", type.getSimpleName(), identity);
        return false;
    }

    /**
     * Adds all items from the collection, skipping any duplicates silently.
     *
     * @param items items to add; null collection is treated as empty
     */
    public void addAll(Collection<? extends T> items) {
        if (items == null) {
            return;
        }
        for (T item : items) {
            addIfAbsent(item);
        }
    }

    /**
     * Atomically removes the item with the given identity.
     *
     * @param identity identity of the item to remove
     * @return {@code true} if the item was removed, {@code false} if it was not found
     */
    public boolean removeByIdentity(String identity) {
        if (identity != null && store.remove(identity) != null) {
            log.info("Removed {} with identity '{}'", type.getSimpleName(), identity);
            return true;
        }
        log.warn("Cannot remove: no {} found with identity '{}'", type.getSimpleName(), identity);
        return false;
    }

    /**
     * Looks up an item by its identity.
     *
     * @param identity the identity to search for
     * @return an {@link Optional} containing the found item, or empty if not present
     */
    public Optional<T> findByIdentity(String identity) {
        T found = (identity == null) ? null : store.get(identity);
        if (found == null) {
            log.warn("Not found: no {} with identity '{}'", type.getSimpleName(), identity);
        }
        return Optional.ofNullable(found);
    }

    /**
     * Returns an unmodifiable snapshot of all stored items.
     * External code cannot modify the repository through the returned list.
     *
     * @return unmodifiable list of all items
     */
    public List<T> findAll() {
        return List.copyOf(store.values());
    }

    /**
     * Returns a sequential {@link Stream} over the items currently in the repository.
     * Unlike {@link #findAll()}, no defensive list copy is allocated upfront, evaluation
     * is lazy, and the returned stream can be consumed only once.
     *
     * @return stream of stored items
     */
    public Stream<T> stream() {
        return store.values().stream();
    }

    /**
     * Returns all stored items sorted according to the provided comparator.
     *
     * @param comparator ordering criterion; must not be null
     * @return unmodifiable list of sorted items
     * @throws IllegalArgumentException if {@code comparator} is null
     */
    public List<T> findAllSorted(Comparator<T> comparator) {
        return findAllSorted(comparator, "custom comparator");
    }

    /**
     * Returns all stored items sorted according to the provided comparator and logs
     * the human-readable sort criterion alongside the returned element count.
     *
     * @param comparator ordering criterion; must not be null
     * @param criterion  description of the sorting criterion for logging
     * @return unmodifiable list of sorted items
     * @throws IllegalArgumentException if {@code comparator} is null
     */
    public List<T> findAllSorted(Comparator<T> comparator, String criterion) {
        if (comparator == null) {
            throw new IllegalArgumentException("Comparator must not be null");
        }
        String label = (criterion == null || criterion.isBlank()) ? "custom comparator" : criterion;
        List<T> sorted = store.values().stream()
                .sorted(comparator)
                .toList();
        log.info("Sorted {} {} items by {}", sorted.size(), type.getSimpleName(), label);
        return sorted;
    }

    /**
     * Returns all stored items sorted by their repository identity keys in the given direction.
     *
     * @param order sort direction ({@link SortOrder#ASC} or {@link SortOrder#DESC}); must not be null
     * @return unmodifiable list of items ordered by identity
     * @throws IllegalArgumentException if {@code order} is null
     */
    public List<T> findAllSortedByIdentity(SortOrder order) {
        if (order == null) {
            throw new IllegalArgumentException("SortOrder must not be null");
        }
        Comparator<Map.Entry<String, T>> keyComparator = Map.Entry.comparingByKey(order.comparator());
        List<T> sorted = store.entrySet().stream()
                .sorted(keyComparator)
                .map(Map.Entry::getValue)
                .toList();
        log.info("Sorted {} {} items by identity ({})", sorted.size(), type.getSimpleName(), order);
        return sorted;
    }

    /**
     * Returns the number of items currently stored.
     *
     * @return item count
     */
    public int size() {
        return store.size();
    }

    // -------------------------------------------------------------------------
    // Internal helpers
    // -------------------------------------------------------------------------

    private String extractIdentity(T item) {
        if (item == null) {
            throw new IllegalArgumentException(type.getSimpleName() + " item must not be null");
        }
        String identity = extractor.identityOf(item);
        if (identity == null || identity.isBlank()) {
            throw new IllegalArgumentException(
                    type.getSimpleName() + " identity must not be null or blank");
        }
        return identity;
    }
}
