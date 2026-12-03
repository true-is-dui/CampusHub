package com.campushub.common.error;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;

@Getter
@RequiredArgsConstructor
public enum ErrorCode {
    INVALID_REQUEST(HttpStatus.BAD_REQUEST, "请求内容无法识别，请检查后重试"),
    VALIDATION_FAILED(HttpStatus.BAD_REQUEST, "请检查填写内容"),
    AUTHENTICATION_REQUIRED(HttpStatus.UNAUTHORIZED, "请登录后再操作"),
    INVALID_CREDENTIALS(HttpStatus.UNAUTHORIZED, "用户名或密码错误"),
    LOGIN_RATE_LIMITED(HttpStatus.TOO_MANY_REQUESTS, "登录尝试过于频繁，请稍后重试"),
    ACCESS_DENIED(HttpStatus.FORBIDDEN, "无权执行此操作"),
    CSRF_VALIDATION_FAILED(HttpStatus.FORBIDDEN, "请求校验失败，请刷新页面后重试"),
    AUTH_SERVICE_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE, "登录服务暂时不可用，请稍后重试"),
    RESOURCE_NOT_FOUND(HttpStatus.NOT_FOUND, "请求的资源不存在"),
    METHOD_NOT_ALLOWED(HttpStatus.METHOD_NOT_ALLOWED, "该请求方式不受支持"),
    REQUEST_TOO_LARGE(HttpStatus.PAYLOAD_TOO_LARGE, "请求内容过大"),
    UNSUPPORTED_MEDIA_TYPE(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "请求内容类型不受支持"),
    INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "系统暂时无法完成请求"),
    USERNAME_ALREADY_EXISTS(HttpStatus.CONFLICT, "用户名已被使用"),
    VERIFICATION_REQUIRED(HttpStatus.FORBIDDEN, "请先通过实名认证"),
    VERIFICATION_SUBMISSION_NOT_ALLOWED(HttpStatus.CONFLICT, "当前状态不能提交实名认证"),
    STUDENT_ID_ALREADY_VERIFIED(HttpStatus.CONFLICT, "该学号已被认证"),
    VERIFICATION_REVIEW_ALREADY_HANDLED(HttpStatus.CONFLICT, "审核记录已处理"),
    SELF_ACCEPT_NOT_ALLOWED(HttpStatus.CONFLICT, "不能接取自己发布的代取服务"),
    PICKUP_STATE_CONFLICT(HttpStatus.CONFLICT, "当前代取状态不允许此操作"),
    ACCEPT_DEADLINE_EXPIRED(HttpStatus.CONFLICT, "接单截止时间已过，代取已取消"),
    COMPLETION_PROOF_NOT_AVAILABLE(HttpStatus.CONFLICT, "完成凭证尚未上传"),
    PICKUP_NOT_COMPLETED(HttpStatus.CONFLICT, "代取尚未完成，不能评价"),
    ALREADY_EVALUATED(HttpStatus.CONFLICT, "已评价过该代取服务"),
    INSUFFICIENT_POINTS(HttpStatus.CONFLICT, "积分余额不足"),
    ALREADY_CHECKED_IN_TODAY(HttpStatus.CONFLICT, "今日已签到，请明天再来"),
    POINT_BALANCE_CONFLICT(HttpStatus.CONFLICT, "积分余额已变化，请刷新后重试");

    private final HttpStatus httpStatus;
    private final String defaultMessage;

    public static ErrorCode fromHttpStatus(HttpStatusCode status) {
        return switch (status.value()) {
            case 400 -> INVALID_REQUEST;
            case 401 -> AUTHENTICATION_REQUIRED;
            case 403 -> ACCESS_DENIED;
            case 404 -> RESOURCE_NOT_FOUND;
            case 405 -> METHOD_NOT_ALLOWED;
            case 413 -> REQUEST_TOO_LARGE;
            case 415 -> UNSUPPORTED_MEDIA_TYPE;
            case 500 -> INTERNAL_ERROR;
            default -> null;
        };
    }
}
