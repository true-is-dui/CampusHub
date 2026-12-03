package com.campushub.common;

import com.campushub.common.enums.ErrorCode;
import com.campushub.common.error.BusinessException;
import com.campushub.common.web.ApiResponse;
import com.campushub.common.web.GlobalExceptionHandler;
import com.campushub.common.web.RequestIdFilter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import java.util.HashSet;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class ContractWebTest {
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new ProbeController())
            .setControllerAdvice(new GlobalExceptionHandler()).addFilters(new RequestIdFilter()).build();

    @Test
    void requestIdIsSharedByBodyHeaderAndLoggingAndClearedAfterEachRequest() throws Exception {
        var ids = new HashSet<String>();
        for (int i = 0; i < 2; i++) {
            var result = mvc.perform(get("/probe").header("X-Request-Id", "client-supplied"))
                    .andExpect(status().isOk()).andReturn();
            String id = result.getResponse().getHeader("X-Request-Id");
            UUID.fromString(id);
            ids.add(id);
            assertThat(result.getResponse().getContentAsString()).contains(id);
            assertThat(MDC.get("requestId")).isNull();
        }
        assertThat(ids).hasSize(2);
    }

    @Test
    void frameworkErrorsRetainHttpMeaningAndHeaders() throws Exception {
        mvc.perform(put("/probe")).andExpect(status().isMethodNotAllowed())
                .andExpect(header().string("Allow", org.hamcrest.Matchers.containsString("GET")))
                .andExpect(jsonPath("$.code").value("METHOD_NOT_ALLOWED"));
        mvc.perform(post("/probe").contentType(MediaType.TEXT_PLAIN).content("text"))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.code").value("UNSUPPORTED_MEDIA_TYPE"));
        mvc.perform(post("/probe").contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_REQUEST"))
                .andExpect(jsonPath("$.errors").isEmpty());
        mvc.perform(get("/probe/oversized")).andExpect(status().isPayloadTooLarge())
                .andExpect(jsonPath("$.code").value("REQUEST_TOO_LARGE"));
    }

    @Test
    void validationHasStructuredDetailsWhileBusinessRejectionHasNone() throws Exception {
        mvc.perform(post("/probe").contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"\"}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors[0].field").value("name"))
                .andExpect(jsonPath("$.errors[0].message").value("名称不能为空"));
        var result = mvc.perform(get("/probe/protected")).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("AUTHENTICATION_REQUIRED"))
                .andExpect(jsonPath("$.errors").isEmpty()).andReturn();
        assertThat(result.getResponse().getContentAsString()).contains(result.getResponse().getHeader("X-Request-Id"));
    }

    @RestController
    static class ProbeController {
        @GetMapping("/probe")
        ApiResponse<String> success(HttpServletRequest request) {
            assertThat(MDC.get("requestId")).isEqualTo(RequestIdFilter.requestId(request));
            return ApiResponse.ok("value", RequestIdFilter.requestId(request));
        }

        @PostMapping(value = "/probe", consumes = MediaType.APPLICATION_JSON_VALUE)
        ApiResponse<Void> submit(@Valid @RequestBody Input input, HttpServletRequest request) {
            return ApiResponse.ok(RequestIdFilter.requestId(request));
        }

        @GetMapping("/probe/protected")
        void protectedResource() { throw new BusinessException(ErrorCode.AUTHENTICATION_REQUIRED); }

        @GetMapping("/probe/oversized")
        void oversized() { throw new MaxUploadSizeExceededException(5); }
    }

    record Input(@NotBlank(message = "名称不能为空") String name) {}
}
