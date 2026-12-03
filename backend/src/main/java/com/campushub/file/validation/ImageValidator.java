package com.campushub.file.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import java.util.Locale;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

/** 校验图片文件名、扩展名与声明的媒体类型。 */
public class ImageValidator implements ConstraintValidator<ValidImage, MultipartFile> {
    @Override
    public boolean isValid(MultipartFile file, ConstraintValidatorContext context) {
        if (file == null) return true;
        String filename = StringUtils.cleanPath(file.getOriginalFilename() == null ? "" : file.getOriginalFilename());
        String extension = StringUtils.getFilenameExtension(filename);
        String message = null;
        if (file.isEmpty()) message = "图片文件不能为空";
        else if (!StringUtils.hasText(filename) || filename.contains("..")) message = "文件名不合法";
        else if (extension == null) message = "文件扩展名不合法";
        else {
            extension = extension.toLowerCase(Locale.ROOT);
            boolean jpeg = "image/jpeg".equals(file.getContentType()) && ("jpg".equals(extension) || "jpeg".equals(extension));
            boolean png = "image/png".equals(file.getContentType()) && "png".equals(extension);
            if (!jpeg && !png) message = "仅支持 JPG 或 PNG 图片";
        }
        if (message == null) return true;
        context.disableDefaultConstraintViolation();
        context.buildConstraintViolationWithTemplate(message).addConstraintViolation();
        return false;
    }
}
