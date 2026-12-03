package com.campushub.evaluation.validation;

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
@Constraint(validatedBy = EvaluationContentValidator.class)
public @interface ValidEvaluationContent {
    String message() default "差评必须填写评价内容";
    Class<?>[] groups() default {};
    Class<? extends Payload>[] payload() default {};
}
