package com.campushub.file.validation;

import com.campushub.file.TestImages;
import jakarta.validation.Validation;
import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.zip.CRC32;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MultipartFile;
import static org.assertj.core.api.Assertions.assertThat;

class ImageValidatorTest {
    record Input(@ValidImage MultipartFile image) {}

    @ParameterizedTest
    @ValueSource(strings = {"png", "jpeg"})
    void acceptsDecodableSupportedImages(String format) {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            assertThat(factory.getValidator().validate(new Input(new MockMultipartFile(
                    "image", "image." + format, "image/" + format, TestImages.bytes(format))))).isEmpty();
        }
    }

    @Test void rejectsTextDisguisedAsPng() {
        assertRejected("not an image".getBytes(), "png", "图片内容无效或已损坏");
    }

    @Test void rejectsContentWhoseFormatDoesNotMatchItsDeclaration() {
        assertRejected(TestImages.bytes("png"), "jpeg", "图片实际格式与文件声明不一致");
    }

    @Test void rejectsTruncatedImageContent() {
        assertRejected(Arrays.copyOf(TestImages.bytes("png"), 40), "png", "图片内容无效或已损坏");
    }

    @Test void rejectsExcessiveDimensionsBeforeDecodingPixels() {
        byte[] bytes = TestImages.bytes("png");
        ByteBuffer.wrap(bytes).putInt(16, 5000).putInt(20, 5000);
        CRC32 crc = new CRC32();
        crc.update(bytes, 12, 17);
        ByteBuffer.wrap(bytes).putInt(29, (int) crc.getValue());
        assertRejected(bytes, "png", "图片不能超过 2000 万像素");
    }

    private void assertRejected(byte[] bytes, String format, String message) {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var input = new Input(new MockMultipartFile("image", "image." + format, "image/" + format, bytes));
            assertThat(factory.getValidator().validate(input)).singleElement().satisfies(error -> {
                assertThat(error.getPropertyPath().toString()).isEqualTo("image");
                assertThat(error.getMessage()).isEqualTo(message);
            });
        }
    }
}
