package com.campushub.evaluation.validation;

import com.campushub.evaluation.dto.EvaluationCreateRequest;
import com.campushub.evaluation.enums.RatingLevel;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import org.springframework.util.StringUtils;

public class EvaluationContentValidator
        implements ConstraintValidator<ValidEvaluationContent, EvaluationCreateRequest> {

    @Override
    public boolean isValid(EvaluationCreateRequest request, ConstraintValidatorContext context) {
        if (request == null || request.getRatingLevel() != RatingLevel.BAD
                || StringUtils.hasText(request.getContent())) {
            return true;
        }

        context.disableDefaultConstraintViolation();
        context.buildConstraintViolationWithTemplate(context.getDefaultConstraintMessageTemplate())
                .addPropertyNode("content")
                .addConstraintViolation();
        return false;
    }
}
