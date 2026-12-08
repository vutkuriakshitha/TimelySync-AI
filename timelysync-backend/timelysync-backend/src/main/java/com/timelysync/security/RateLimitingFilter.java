package com.timelysync.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Lightweight in-memory fixed-window rate limiter, per client IP:
 * - auth endpoints (login/register/forgot/reset password): against brute force
 * - AI endpoints (/api/ai/**): so one client can't use up the LLM quota
 *
 * The client IP is request.getRemoteAddr(). With
 * server.forward-headers-strategy=native, Tomcat fills it from X-Forwarded-For
 * only when the request came through a trusted (internal) proxy such as the
 * hosting platform's load balancer, so a client can't fake its IP by sending
 * that header itself.
 *
 * Process-local: fine for one instance; use Redis for several.
 */
@Component
public class RateLimitingFilter extends OncePerRequestFilter {

    @Value("${timelysync.app.rateLimit.maxRequests:20}")
    private int maxAuthRequests;

    @Value("${timelysync.app.rateLimit.aiMaxRequests:30}")
    private int maxAiRequests;

    @Value("${timelysync.app.rateLimit.windowMs:60000}")
    private long windowMs;

    private static final class Bucket {
        long windowStart;
        int count;
    }

    private final Map<String, Bucket> buckets = new ConcurrentHashMap<>();

    private static boolean isAuthPath(String path) {
        return path.startsWith("/api/auth/login")
                || path.startsWith("/api/auth/register")
                || path.startsWith("/api/auth/forgot-password")
                || path.startsWith("/api/auth/reset-password");
    }

    private static boolean isAiPath(String path) {
        return path.startsWith("/api/ai/");
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getServletPath();
        return !(isAuthPath(path) || isAiPath(path));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        String path = request.getServletPath();
        boolean ai = isAiPath(path);
        String key = (ai ? "ai:" : "auth:") + request.getRemoteAddr();
        int limit = ai ? maxAiRequests : maxAuthRequests;

        if (!tryConsume(key, limit)) {
            response.setStatus(429);
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("timestamp", Instant.now().toString());
            body.put("status", 429);
            body.put("error", "Too Many Requests");
            body.put("message", ai
                    ? "Too many AI requests. Please wait a minute and try again."
                    : "Too many attempts. Please try again later.");
            new ObjectMapper().writeValue(response.getOutputStream(), body);
            return;
        }
        filterChain.doFilter(request, response);
    }

    boolean tryConsume(String key, int limit) {
        long now = System.currentTimeMillis();
        Bucket bucket = buckets.computeIfAbsent(key, k -> new Bucket());
        synchronized (bucket) {
            if (now - bucket.windowStart > windowMs) {
                bucket.windowStart = now;
                bucket.count = 0;
            }
            bucket.count++;
            return bucket.count <= limit;
        }
    }
}
