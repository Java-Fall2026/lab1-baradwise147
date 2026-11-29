package ua.beauty.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import ua.beauty.model.BeautyService;

/**
 * Validator for {@link ValidServicePricing}.
 * Verifies the cross-field business rule: {@code price >= durationMinutes * minPricePerMinute}.
 */
public class ServicePricingValidator implements ConstraintValidator<ValidServicePricing, BeautyService> {

    private double minPricePerMinute;

    @Override
    public void initialize(ValidServicePricing constraintAnnotation) {
        this.minPricePerMinute = constraintAnnotation.minPricePerMinute();
    }

    @Override
    public boolean isValid(BeautyService service, ConstraintValidatorContext context) {
        if (service == null) {
            return true;
        }
        // Defer non-positive duration or price errors to dedicated field-level @Min / @Positive annotations
        if (service.getDurationMinutes() <= 0 || service.getPrice() <= 0) {
            return true;
        }
        double minimumRequiredPrice = service.getDurationMinutes() * minPricePerMinute;
        return Double.compare(service.getPrice(), minimumRequiredPrice) >= 0;
    }
}
