package com.campushub.common.text;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class TextPreviewTest {

    @ParameterizedTest
    @ValueSource(ints = {50, 100})
    void keepsTheWholeEmojiAtThePreviewBoundary(int limit) {
        String preview = "字".repeat(limit - 1) + "📦";
        assertThat(TextPreview.truncate(preview, limit)).isEqualTo(preview);
        assertThat(TextPreview.truncate(preview + "。", limit)).isEqualTo(preview);
    }
}
