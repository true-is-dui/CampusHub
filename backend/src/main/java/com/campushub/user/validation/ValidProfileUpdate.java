package com.campushub.user.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import java.lang.annotation.*;

@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Documented
@Constraint(validatedBy = ProfileUpdateValidator.class)
public @interface ValidProfileUpdate {
    String message() default "至少提交一个要修改的字段";
    Class<?>[] groups() default {};
    Class<? extends Payload>[] payload() default {};
}
