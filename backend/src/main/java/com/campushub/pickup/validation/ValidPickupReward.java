package com.campushub.pickup.validation;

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
@Constraint(validatedBy = PickupRewardValidator.class)
public @interface ValidPickupReward {
    String message() default "有报酬服务必须填写金额，无报酬服务不能填写金额";
    Class<?>[] groups() default {};
    Class<? extends Payload>[] payload() default {};
}
