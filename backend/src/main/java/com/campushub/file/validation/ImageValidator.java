package com.campushub.file.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import java.io.IOException;
import java.util.Locale;
import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageInputStream;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

/** 校验图片声明、实际格式、像素数量和可解码内容。 */
public class ImageValidator implements ConstraintValidator<ValidImage, MultipartFile> {
    private static final long MAX_PIXELS = 20_000_000;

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
        if (message == null) message = contentError(file);
        if (message == null) return true;
        context.disableDefaultConstraintViolation();
        context.buildConstraintViolationWithTemplate(message).addConstraintViolation();
        return false;
    }

    private String contentError(MultipartFile file) {
        try (var source = file.getInputStream(); var input = new MemoryCacheImageInputStream(source)) {
            var readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) return "图片内容无效或已损坏";
            var reader = readers.next();
            try {
                reader.setInput(input);
                String expectedFormat = "image/png".equals(file.getContentType()) ? "PNG" : "JPEG";
                if (!expectedFormat.equalsIgnoreCase(reader.getFormatName())) {
                    return "图片实际格式与文件声明不一致";
                }
                long pixels = (long) reader.getWidth(0) * reader.getHeight(0);
                if (pixels > MAX_PIXELS) return "图片不能超过 2000 万像素";
                reader.read(0);
                return null;
            } finally {
                reader.dispose();
            }
        } catch (IOException exception) {
            return "图片内容无效或已损坏";
        }
    }

}
