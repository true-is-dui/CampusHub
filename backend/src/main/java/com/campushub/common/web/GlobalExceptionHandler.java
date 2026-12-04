package com.campushub.common.web;

import com.campushub.common.enums.ErrorCode;
import com.campushub.common.error.BusinessException;
import com.campushub.common.error.FieldValidationException;
import com.campushub.common.error.LoginRateLimitException;
import jakarta.servlet.http.HttpServletRequest;
import java.util.ArrayList;
import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.validation.FieldError;
import org.springframework.validation.ObjectError;
import org.springframework.validation.method.ParameterErrors;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

@RestControllerAdvice
@Slf4j
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {
    @ExceptionHandler(LoginRateLimitException.class)
    public ResponseEntity<Object> handleLoginRateLimit(LoginRateLimitException ex, HttpServletRequest request) {
        return ResponseEntity.status(ex.getErrorCode().getHttpStatus())
                .contentType(MediaType.APPLICATION_JSON)
                .header(HttpHeaders.RETRY_AFTER, Long.toString(ex.getRetryAfterSeconds()))
                .body(ErrorResponse.of(ex.getErrorCode(), ex.getMessage(), RequestIdFilter.requestId(request)));
    }

    @ExceptionHandler(FieldValidationException.class)
    public ResponseEntity<ErrorResponse> handleFieldValidation(FieldValidationException ex, HttpServletRequest request) {
        var details = List.of(new ValidationError(ex.getField(), ex.getMessage()));
        return ResponseEntity.badRequest().contentType(MediaType.APPLICATION_JSON)
                .body(ErrorResponse.validation(details, RequestIdFilter.requestId(request)));
    }

    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<Object> handleBusiness(BusinessException ex, HttpServletRequest request) {
        return ResponseEntity.status(ex.getErrorCode().getHttpStatus())
                .contentType(MediaType.APPLICATION_JSON)
                .body(ErrorResponse.of(ex.getErrorCode(), ex.getMessage(), RequestIdFilter.requestId(request)));
    }

    @ExceptionHandler({BadCredentialsException.class,
            UsernameNotFoundException.class})
    public ResponseEntity<Object> handleCredentials(Exception ex, HttpServletRequest request) {
        var code = ErrorCode.INVALID_CREDENTIALS;
        return ResponseEntity.status(code.getHttpStatus()).contentType(MediaType.APPLICATION_JSON).body(
                ErrorResponse.of(code, code.getDefaultMessage(), RequestIdFilter.requestId(request)));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<Object> handleUnexpected(Exception ex, WebRequest request) {
        return handleExceptionInternal(ex, null, new HttpHeaders(), HttpStatus.INTERNAL_SERVER_ERROR, request);
    }

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException ex,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        var details = ex.getAllErrors().stream().map(this::validationDetail).distinct().toList();
        return handleExceptionInternal(ex, ErrorResponse.validation(details, requestId(request)), headers, status, request);
    }

    @Override
    protected ResponseEntity<Object> handleHandlerMethodValidationException(HandlerMethodValidationException ex,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        if (ex.isForReturnValue()) return handleExceptionInternal(ex, null, headers, status, request);
        List<ValidationError> details = new ArrayList<>();
        for (var result : ex.getParameterValidationResults()) {
            if (result instanceof ParameterErrors errors) {
                errors.getAllErrors().stream().map(this::validationDetail).forEach(details::add);
            } else {
                String field = result.getMethodParameter().getParameterName();
                result.getResolvableErrors().forEach(error ->
                        details.add(new ValidationError(field, error.getDefaultMessage())));
            }
        }
        ex.getCrossParameterValidationResults().forEach(error ->
                details.add(new ValidationError(null, error.getDefaultMessage())));
        return handleExceptionInternal(ex, ErrorResponse.validation(details.stream().distinct().toList(),
                requestId(request)), headers, status, request);
    }

    private ValidationError validationDetail(ObjectError error) {
        String field = error instanceof FieldError fieldError ? fieldError.getField() : null;
        String message = error instanceof FieldError fieldError && fieldError.isBindingFailure()
                ? "字段类型不正确" : error.getDefaultMessage();
        return new ValidationError(field, message);
    }

    @Override
    protected ResponseEntity<Object> handleExceptionInternal(Exception ex, Object body, HttpHeaders headers,
            HttpStatusCode status, WebRequest request) {
        if (status.is5xxServerError()) log.error("Request failed requestId={}", requestId(request), ex);
        return super.handleExceptionInternal(ex, body, headers, status, request);
    }

    @Override
    protected ResponseEntity<Object> createResponseEntity(Object body, HttpHeaders headers,
            HttpStatusCode status, WebRequest request) {
        ErrorCode code = ErrorCode.fromHttpStatus(status);
        if (!(body instanceof ErrorResponse) && code != null) {
            body = ErrorResponse.of(code, code.getDefaultMessage(), requestId(request));
        }
        if ("HEAD".equals(((ServletWebRequest) request).getRequest().getMethod())) body = null;
        if (body instanceof ErrorResponse) {
            var jsonHeaders = new HttpHeaders();
            jsonHeaders.putAll(headers);
            jsonHeaders.setContentType(MediaType.APPLICATION_JSON);
            headers = jsonHeaders;
        }
        return super.createResponseEntity(body, headers, status, request);
    }

    private String requestId(WebRequest request) {
        return RequestIdFilter.requestId(((ServletWebRequest) request).getRequest());
    }
}
