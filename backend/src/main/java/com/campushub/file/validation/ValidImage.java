package com.campushub.file.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import java.lang.annotation.*;

@Target({ElementType.FIELD, ElementType.PARAMETER})
@Retention(RetentionPolicy.RUNTIME)
@Documented
@Constraint(validatedBy = ImageValidator.class)
public @interface ValidImage {
    String message() default "请上传有效的 JPG 或 PNG 图片";
    Class<?>[] groups() default {};
    Class<? extends Payload>[] payload() default {};
}
