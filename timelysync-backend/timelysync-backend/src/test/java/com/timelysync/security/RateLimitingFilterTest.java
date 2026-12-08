package com.timelysync.security;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.util.ReflectionTestUtils;

class RateLimitingFilterTest {

    private RateLimitingFilter filter(int authLimit) {
        RateLimitingFilter filter = new RateLimitingFilter();
        ReflectionTestUtils.setField(filter, "maxAuthRequests", authLimit);
        ReflectionTestUtils.setField(filter, "maxAiRequests", 2);
        ReflectionTestUtils.setField(filter, "windowMs", 60000L);
        return filter;
    }

    private int send(RateLimitingFilter filter, String path, String forwardedFor) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", path);
        request.setServletPath(path);
        request.setRemoteAddr("203.0.113.7");
        request.addHeader("X-Forwarded-For", forwardedFor);
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request, response, new MockFilterChain());
        return response.getStatus();
    }

    @Test
    void changingXForwardedForDoesNotResetTheLoginLimit() throws Exception {
        RateLimitingFilter filter = filter(3);
        for (int i = 0; i < 3; i++) {
            assertEquals(200, send(filter, "/api/auth/login", "10.0.0." + i));
        }
        assertEquals(429, send(filter, "/api/auth/login", "10.0.0.99"));
    }

    @Test
    void aiEndpointsHaveTheirOwnLimit() throws Exception {
        RateLimitingFilter filter = filter(100);
        assertEquals(200, send(filter, "/api/ai/smart-intake", "x"));
        assertEquals(200, send(filter, "/api/ai/smart-intake", "x"));
        assertEquals(429, send(filter, "/api/ai/smart-intake", "x"));
        assertEquals(200, send(filter, "/api/auth/login", "x"));
    }

    @Test
    void otherEndpointsAreNotLimited() throws Exception {
        RateLimitingFilter filter = filter(1);
        for (int i = 0; i < 5; i++) {
            assertEquals(200, send(filter, "/api/tasks", "x"));
        }
    }
}
