package ua.beauty.model;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import ua.beauty.util.BeautyUtils;
import ua.beauty.validation.ValidServicePricing;

import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.Objects;

/**
 * Mutable entity representing a service provided by the Beauty Salon.
 * Remains a class because {@code price} is mutable (✎).
 * Natural ordering is defined by {@code serviceCode}, which is consistent with {@link #equals(Object)}.
 * Input validation is declared via Jakarta Validation annotations so Jackson can deserialize
 * raw records from JSON/YAML before Bean Validation inspects all constraint violations.
 */
@ValidServicePricing
public final class BeautyService implements Comparable<BeautyService> {

    private static final Comparator<String> NULL_SAFE_CODE_ORDER =
            Comparator.nullsLast(String::compareTo);

    @NotBlank(message = "Код послуги не може бути порожнім")
    @Pattern(regexp = "^SRV-[A-Z0-9]{1,6}$", message = "Код послуги має відповідати формату SRV-XXX (наприклад, SRV-H01)")
    private final String serviceCode;

    @NotBlank(message = "Назва послуги не може бути порожньою")
    @Size(min = 2, max = 80, message = "Назва послуги має містити від 2 до 80 символів")
    private final String name;

    @NotNull(message = "Категорія послуги є обов'язковою")
    private final ServiceCategory category;

    @Min(value = 15, message = "Тривалість послуги має бути щонайменше 15 хвилин")
    @Max(value = 240, message = "Тривалість послуги не може перевищувати 240 хвилин")
    private final int durationMinutes;

    @JsonIgnore
    private final LocalDateTime createdAt;

    @Positive(message = "Ціна послуги має бути більшою за 0")
    private double price;

    @JsonCreator
    public BeautyService(
            @JsonProperty("serviceCode") String serviceCode,
            @JsonProperty("name") String name,
            @JsonProperty("category") ServiceCategory category,
            @JsonProperty("durationMinutes") int durationMinutes,
            @JsonProperty("price") double price) {
        this.serviceCode = (serviceCode != null) ? serviceCode.trim() : null;
        this.name = (name != null) ? name.trim() : null;
        this.category = category;
        this.durationMinutes = durationMinutes;
        this.price = price;
        this.createdAt = LocalDateTime.now();
    }

    public static BeautyService of(String serviceCode, String name, ServiceCategory category,
                                   int durationMinutes, double price) {
        return new BeautyService(serviceCode, name, category, durationMinutes, price);
    }

    public String getServiceCode() {
        return serviceCode;
    }

    public String getName() {
        return name;
    }

    public ServiceCategory getCategory() {
        return category;
    }

    public int getDurationMinutes() {
        return durationMinutes;
    }

    public double getPrice() {
        return price;
    }

    @JsonIgnore
    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    /**
     * Sets a new price for the service during runtime mutations.
     *
     * @param price new price, strictly greater than 0
     */
    public final void setPrice(double price) {
        BeautyUtils.requirePositive(price, "Service price");
        this.price = price;
    }

    /**
     * Compares services by their unique {@code serviceCode}.
     * Consistent with {@link #equals(Object)}: returns 0 if and only if service codes are equal.
     *
     * @param other another service to compare with
     * @return negative, zero, or positive integer per {@link Comparable} contract
     */
    @Override
    public int compareTo(BeautyService other) {
        Objects.requireNonNull(other, "Cannot compare BeautyService to null");
        return NULL_SAFE_CODE_ORDER.compare(this.serviceCode, other.serviceCode);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (o == null || getClass() != o.getClass()) {
            return false;
        }
        BeautyService that = (BeautyService) o;
        return Objects.equals(serviceCode, that.serviceCode);
    }

    @Override
    public int hashCode() {
        return Objects.hash(serviceCode);
    }

    @Override
    public String toString() {
        return "BeautyService{" +
                "serviceCode='" + serviceCode + '\'' +
                ", name='" + name + '\'' +
                ", category=" + category +
                ", durationMinutes=" + durationMinutes +
                ", price=" + price +
                ", createdAt=" + createdAt +
                '}';
    }
}
