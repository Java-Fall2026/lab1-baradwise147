package ua.beauty.repository;

import java.util.Comparator;

/**
 * Sort direction for identity-ordered repository queries.
 * Encapsulates comparator selection so callers never pass raw strings like {@code "asc"}.
 */
public enum SortOrder {
    ASC,
    DESC;

    /**
     * Returns a natural-order or reverse-order comparator matching this sort direction.
     *
     * @param <T> comparable key type
     * @return ascending comparator for {@link #ASC}, descending for {@link #DESC}
     */
    public <T extends Comparable<? super T>> Comparator<T> comparator() {
        return switch (this) {
            case ASC -> Comparator.naturalOrder();
            case DESC -> Comparator.reverseOrder();
        };
    }
}
