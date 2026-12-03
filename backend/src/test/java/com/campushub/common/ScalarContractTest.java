package com.campushub.common;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.campushub.common.page.PageResult;
import com.campushub.config.JsonConfig;
import com.campushub.pickup.dto.PickupSummary;
import com.campushub.pickup.enums.Campus;
import com.campushub.user.dto.UserMeResponse;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.json.JsonTest;
import org.springframework.context.annotation.Import;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@JsonTest
@Import(JsonConfig.class)
class ScalarContractTest {
    @Autowired ObjectMapper mapper;

    @Test
    void idsKeepAllDigitsWhileCountersRemainNumbersAndNullKeysRemainPresent() throws Exception {
        var json = mapper.valueToTree(UserMeResponse.builder()
                .userId(9007199254740993L).pointBalance(30L).build());
        assertThat(json.path("userId").asText()).isEqualTo("9007199254740993");
        assertThat(json.path("userId").isTextual()).isTrue();
        assertThat(json.path("pointBalance").isIntegralNumber()).isTrue();
        assertThat(json.has("college") && json.path("college").isNull()).isTrue();
        var page = mapper.valueToTree(PageResult.of(new Page<>(1, 20, 42)));
        assertThat(page.path("total").isIntegralNumber()).isTrue();
        assertThat(page.path("list").isArray()).isTrue();
    }

    @Test
    void rewardsAreIntegersAndLocalTimeRetainsFractionalSeconds() {
        var json = mapper.valueToTree(PickupSummary.builder().rewardAmount(20).campus(Campus.XIANLIN)
                .createdAt(LocalDateTime.of(2026, 12, 1, 12, 30, 0, 123000000)).build());
        assertThat(json.path("rewardAmount").isIntegralNumber()).isTrue();
        assertThat(json.path("campus").asText()).isEqualTo("XIANLIN");
        assertThat(json.path("createdAt").asText()).isEqualTo("2026-12-01T12:30:00.123");
    }

    @Test
    void numericEnumOrdinalsAreRejected() {
        assertThatThrownBy(() -> mapper.readValue("1", Campus.class))
                .isInstanceOf(com.fasterxml.jackson.databind.exc.InvalidFormatException.class);
    }
}
