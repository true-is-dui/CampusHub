package com.campushub.verification.dto;

import com.campushub.common.validation.TextRules;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.Data;
import org.hibernate.validator.constraints.CodePointLength;
import org.springdoc.core.annotations.ParameterObject;

/**
 * 实名认证申请的文本字段，认证图片由 Controller 单独接收。
 *
 * <p>仅承载文本字段并做声明式格式校验；认证材料图片作为独立 {@code @RequestPart} 接收，
 * 不放进本 DTO。学号/姓名为必填，约束逐字对齐契约。
 */
@Data
@ParameterObject
public class VerificationSubmitRequest {

    @NotBlank(message = "学号不能为空")
    @Pattern(regexp = "^\\d{6,20}$", message = "学号必须为 6-20 位数字")
    private String studentId;

    @NotBlank(message = "真实姓名不能为空")
    @Schema(minLength = 2, maxLength = 20)
    @CodePointLength(min = 2, max = 20, message = "真实姓名长度需为 2-20 个字符")
    @Pattern(regexp = TextRules.NAME_PATTERN, message = "真实姓名首尾不能有空白，内容不能含控制字符")
    private String realName;
}
