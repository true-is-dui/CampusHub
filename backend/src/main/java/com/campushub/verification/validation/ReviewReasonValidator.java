package com.campushub.verification.validation;

import com.campushub.verification.enums.AdminHandleResult;
import com.campushub.verification.dto.AdminHandleRequest;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import org.springframework.util.StringUtils;

public class ReviewReasonValidator
        implements ConstraintValidator<ValidReviewReason, AdminHandleRequest> {

    @Override
    public boolean isValid(AdminHandleRequest request, ConstraintValidatorContext context) {
        if (request == null || request.getResult() != AdminHandleResult.REJECT
                || StringUtils.hasText(request.getReason())) {
            return true;
        }

        context.disableDefaultConstraintViolation();
        context.buildConstraintViolationWithTemplate(context.getDefaultConstraintMessageTemplate())
                .addPropertyNode("reason")
                .addConstraintViolation();
        return false;
    }
}
