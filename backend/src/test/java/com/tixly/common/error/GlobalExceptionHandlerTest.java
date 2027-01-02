package com.tixly.common.error;

import com.tixly.common.web.TraceIdFilter;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.notNullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = GlobalExceptionHandlerTest.TestController.class)
@Import({GlobalExceptionHandlerTest.TestController.class, GlobalExceptionHandler.class, TraceIdFilter.class})
class GlobalExceptionHandlerTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void businessExceptionReturnsStandardContractAndEchoesTraceId() throws Exception {
        mockMvc.perform(get("/test/sold-out").header(TraceIdFilter.TRACE_ID_HEADER, "req-123"))
                .andExpect(status().isConflict())
                .andExpect(header().string(TraceIdFilter.TRACE_ID_HEADER, "req-123"))
                .andExpect(jsonPath("$.code").value("SOLD_OUT"))
                .andExpect(jsonPath("$.message").value("Not enough tickets left"))
                .andExpect(jsonPath("$.traceId").value("req-123"));
    }

    @Test
    void validationErrorReturns400AndFieldDetails() throws Exception {
        mockMvc.perform(post("/test/validate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(header().exists(TraceIdFilter.TRACE_ID_HEADER))
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.message", containsString("name:")))
                .andExpect(jsonPath("$.traceId", notNullValue()));
    }

    @Test
    void unexpectedExceptionHidesInternalDetails() throws Exception {
        mockMvc.perform(get("/test/boom"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"))
                .andExpect(jsonPath("$.message").value("An unexpected error occurred"))
                .andExpect(jsonPath("$.message", not(containsString("secret-db-password"))));
    }

    @Test
    void unsafeIncomingTraceIdIsReplaced() throws Exception {
        mockMvc.perform(get("/test/sold-out").header(TraceIdFilter.TRACE_ID_HEADER, "bad id\nforged log"))
                .andExpect(status().isConflict())
                .andExpect(header().string(TraceIdFilter.TRACE_ID_HEADER, not(containsString("\n"))));
    }

    @RestController
    @RequestMapping("/test")
    static class TestController {

        @GetMapping("/sold-out")
        public void soldOut() {
            throw new ApiException(HttpStatus.CONFLICT, "SOLD_OUT", "Not enough tickets left");
        }

        @PostMapping("/validate")
        public void validate(@Valid @RequestBody SampleRequest body) {
        }

        @GetMapping("/boom")
        public void boom() {
            throw new RuntimeException("boom with secret-db-password");
        }
    }

    record SampleRequest(@NotBlank(message = "must not be blank") String name) {
    }
}
