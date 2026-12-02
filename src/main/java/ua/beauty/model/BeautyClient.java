package ua.beauty.model;

import ua.beauty.util.BeautyUtils;

import java.time.LocalDate;
import java.util.Comparator;
import java.util.Objects;

/**
 * Immutable entity representing a client in the Beauty Salon.
 * Implemented as a record.
 * Validation and normalization are executed inside the compact constructor.
 * Natural ordering compares by {@code name}, then {@code birthDate}, then {@code phone},
 * guaranteeing full consistency with the compiler-generated {@link #equals(Object)}.
 */
public record BeautyClient(
        String phone,
        String name,
        LocalDate birthDate
) implements Comparable<BeautyClient> {

    private static final Comparator<BeautyClient> NATURAL_ORDER =
            Comparator.comparing(BeautyClient::name)
                    .thenComparing(BeautyClient::birthDate)
                    .thenComparing(BeautyClient::phone);

    public BeautyClient {
        phone = BeautyUtils.normalize(phone);
        name = BeautyUtils.normalize(name);

        BeautyUtils.validatePhone(phone);
        BeautyUtils.validateName(name, "Client");
        BeautyUtils.validateBirthDate(birthDate);
    }

    /**
     * Compares clients by {@code name}, breaking ties by {@code birthDate} and {@code phone}.
     * Consistent with record {@link #equals(Object)}: returns 0 if and only if all components match.
     *
     * @param other another client to compare with
     * @return negative, zero, or positive integer per {@link Comparable} contract
     */
    @Override
    public int compareTo(BeautyClient other) {
        Objects.requireNonNull(other, "Cannot compare BeautyClient to null");
        return NATURAL_ORDER.compare(this, other);
    }
}
