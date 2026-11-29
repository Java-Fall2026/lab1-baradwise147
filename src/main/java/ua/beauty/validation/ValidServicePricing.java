package ua.beauty.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Class-level cross-field validation constraint ensuring that a {@code BeautyService}
 * price is economically consistent with its duration (minimum price per minute).
 */
@Documented
@Constraint(validatedBy = ServicePricingValidator.class)
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
public @interface ValidServicePricing {

    String message() default "Ціна послуги занадто низька для її тривалості (мінімум 3.00 грн/хв)";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};

    /**
     * Minimum allowed price per minute of service duration.
     *
     * @return minimum price per minute in UAH
     */
    double minPricePerMinute() default 3.0;
}
