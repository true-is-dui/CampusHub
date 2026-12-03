package com.campushub.file;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import javax.imageio.ImageIO;

/** 生成可解码的测试图片。 */
public final class TestImages {
    private TestImages() {}

    public static byte[] bytes(String format) {
        try (var output = new ByteArrayOutputStream()) {
            ImageIO.write(new BufferedImage(2, 2, BufferedImage.TYPE_INT_RGB), format, output);
            return output.toByteArray();
        } catch (IOException exception) {
            throw new IllegalStateException("生成测试图片失败", exception);
        }
    }
}
