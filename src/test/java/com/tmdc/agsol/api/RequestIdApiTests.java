package com.tmdc.agsol.api;

import org.junit.jupiter.api.Test;

import static org.hamcrest.Matchers.matchesPattern;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;

class RequestIdApiTests extends ApiTestSupport {

    @Test
    void everyResponseCarriesARequestId() throws Exception {
        mvc.perform(get("/api/v1/auth/me"))
                .andExpect(header().string("X-Request-Id", matchesPattern("[0-9a-f-]{36}")));
    }

    @Test
    void vercelsRequestIdIsReused() throws Exception {
        mvc.perform(get("/actuator/health").header("x-vercel-id", "fra1::dub1::abc12-1793449473159-1eaf5a1c4799"))
                .andExpect(header().string("X-Request-Id", "fra1::dub1::abc12-1793449473159-1eaf5a1c4799"));
    }

    @Test
    void unsafeClientIdsAreReplaced() throws Exception {
        mvc.perform(get("/actuator/health").header("X-Request-Id", "evil\nFAKE LOG LINE"))
                .andExpect(header().string("X-Request-Id", matchesPattern("[0-9a-f-]{36}")));
    }
}
