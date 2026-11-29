package ua.beauty.model;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Past;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.Comparator;
import java.util.Objects;

/**
 * Immutable entity representing a client in the Beauty Salon.
 * Implemented as a record.
 * Whitespace normalization happens in the compact constructor, while field constraints
 * are declared via Jakarta Validation annotations so Jackson can deserialize invalid entries
 * for centralized Bean Validation reporting.
 * Natural ordering compares by {@code name}, then {@code birthDate}, then {@code phone},
 * guaranteeing full consistency with the compiler-generated {@link #equals(Object)}.
 */
public record BeautyClient(
        @NotBlank(message = "Номер телефону клієнта не може бути порожнім")
        @Pattern(regexp = "^\\+380\\d{9}$", message = "Номер телефону має відповідати формату +380XXXXXXXXX")
        String phone,

        @NotBlank(message = "Ім'я клієнта не може бути порожнім")
        @Size(min = 2, max = 60, message = "Ім'я клієнта має містити від 2 до 60 символів")
        String name,

        @NotNull(message = "Дата народження клієнта є обов'язковою")
        @Past(message = "Дата народження має бути в минулому")
        LocalDate birthDate
) implements Comparable<BeautyClient> {

    private static final Comparator<BeautyClient> NATURAL_ORDER =
            Comparator.comparing(BeautyClient::name, Comparator.nullsLast(String::compareTo))
                    .thenComparing(BeautyClient::birthDate, Comparator.nullsLast(LocalDate::compareTo))
                    .thenComparing(BeautyClient::phone, Comparator.nullsLast(String::compareTo));

    public BeautyClient {
        phone = (phone != null) ? phone.trim() : null;
        name = (name != null) ? name.trim() : null;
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
