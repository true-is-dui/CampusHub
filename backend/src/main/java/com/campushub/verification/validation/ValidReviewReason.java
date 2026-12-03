package com.campushub.verification.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Documented
@Constraint(validatedBy = ReviewReasonValidator.class)
public @interface ValidReviewReason {
    String message() default "驳回时必须填写驳回原因";
    Class<?>[] groups() default {};
    Class<? extends Payload>[] payload() default {};
}
