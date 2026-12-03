package com.campushub.user.dto;

import com.campushub.file.validation.ValidImage;
import com.campushub.user.validation.ValidProfileUpdate;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;
import org.springframework.web.multipart.MultipartFile;

/** 编辑资料表单；提供的字段参与更新。 */
@Data
@ValidProfileUpdate
public class UpdateProfileRequest {

    @Size(min = 1, max = 20, message = "昵称长度需为 1-20 个字符")
    @Pattern(regexp = "[\\s\\S]*[^\\s\\p{Z}][\\s\\S]*", message = "昵称不能全为空白字符")
    private String nickname;

    @ValidImage
    private MultipartFile avatar;

    @Size(max = 50, message = "学院不能超过 50 个字符")
    private String college;

    @Size(max = 100, message = "联系方式不能超过 100 个字符")
    private String contact;
}
