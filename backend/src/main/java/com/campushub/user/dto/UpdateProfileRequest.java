package com.campushub.user.dto;

import com.campushub.common.validation.TextRules;
import com.campushub.file.validation.ValidImage;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;
import org.hibernate.validator.constraints.CodePointLength;
import org.springframework.web.multipart.MultipartFile;

/** 编辑资料表单；提供的字段参与更新。 */
@Data
public class UpdateProfileRequest {

    @Schema(minLength = 1, maxLength = 20)
    @CodePointLength(min = 1, max = 20, message = "昵称长度需为 1-20 个字符")
    @Pattern(regexp = TextRules.NAME_PATTERN, message = "昵称首尾不能有空白，内容不能含控制字符")
    private String nickname;

    @ValidImage
    private MultipartFile avatar;

    @Size(max = 50, message = "学院不能超过 50 个字符")
    private String college;

    @Size(max = 100, message = "联系方式不能超过 100 个字符")
    private String contact;
}
