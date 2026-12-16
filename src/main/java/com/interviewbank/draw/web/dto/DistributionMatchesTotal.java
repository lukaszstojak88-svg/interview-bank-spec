package com.interviewbank.draw.web.dto;

import jakarta.validation.Constraint;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import jakarta.validation.Payload;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.util.Objects;

/**
 * The difficulty distribution of a {@link DrawRequest}, when given, has no missing or negative values and adds up to
 * {@code totalCount} (FR-015). Violations are reported on the {@code difficultyDistribution} field.
 */
@Documented
@Constraint(validatedBy = DistributionMatchesTotal.Validator.class)
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
public @interface DistributionMatchesTotal {

    String message() default "{validation.draw.distribution-sum}";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};

    class Validator implements ConstraintValidator<DistributionMatchesTotal, DrawRequest> {

        @Override
        public boolean isValid(DrawRequest request, ConstraintValidatorContext context) {
            if (request.totalCount() == null || request.difficultyDistribution() == null) {
                return true;
            }
            boolean negative = request.difficultyDistribution().values().stream()
                    .anyMatch(value -> value == null || value < 0);
            int sum = request.difficultyDistribution().values().stream().filter(Objects::nonNull)
                    .mapToInt(Integer::intValue).sum();
            if (!negative && sum == request.totalCount()) {
                return true;
            }
            context.disableDefaultConstraintViolation();
            context.buildConstraintViolationWithTemplate(negative
                            ? "{validation.draw.distribution-negative}" : context.getDefaultConstraintMessageTemplate())
                    .addPropertyNode("difficultyDistribution")
                    .addConstraintViolation();
            return false;
        }
    }
}
