package com.campushub.pickup.validation;

import com.campushub.pickup.enums.RewardType;
import com.campushub.pickup.dto.PickupCreateRequest;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

public class PickupRewardValidator
        implements ConstraintValidator<ValidPickupReward, PickupCreateRequest> {

    @Override
    public boolean isValid(PickupCreateRequest request, ConstraintValidatorContext context) {
        if (request == null || request.getRewardType() == null
                || (request.getRewardType() == RewardType.PAID
                    ? request.getRewardAmount() != null
                    : request.getRewardAmount() == null)) {
            return true;
        }

        context.disableDefaultConstraintViolation();
        context.buildConstraintViolationWithTemplate(context.getDefaultConstraintMessageTemplate())
                .addPropertyNode("rewardAmount")
                .addConstraintViolation();
        return false;
    }
}
