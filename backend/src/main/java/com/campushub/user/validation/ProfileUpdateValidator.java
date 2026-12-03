package com.campushub.user.validation;

import com.campushub.user.dto.UpdateProfileRequest;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

public class ProfileUpdateValidator implements ConstraintValidator<ValidProfileUpdate, UpdateProfileRequest> {
    @Override
    public boolean isValid(UpdateProfileRequest value, ConstraintValidatorContext context) {
        return value == null || value.getNickname() != null || value.getCollege() != null
                || value.getContact() != null || value.getAvatar() != null;
    }
}
