package com.lifora.api.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.MediaType;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Lightweight in-memory sliding-window rate limiter for sensitive endpoints.
 * For multi-instance deployments, swap this for a Redis-backed limiter.
 */
public class RateLimitFilter extends OncePerRequestFilter {
    private final Map<String, Deque<Long>> buckets = new ConcurrentHashMap<>();

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String path = request.getRequestURI();
        String ip = clientIp(request);
        long now = System.currentTimeMillis();
        int limit = -1;
        long windowMs = 60_000L;

        if (path.equals("/api/v1/auth/login")) {
            limit = 30; windowMs = 15 * 60_000L;
        } else if (path.equals("/api/v1/auth/register")) {
            limit = 20; windowMs = 60 * 60_000L;
        } else if (path.startsWith("/api/v1/ai/")) {
            limit = 60; windowMs = 60_000L;
        } else if (path.contains("/run")) {
            limit = 60; windowMs = 60_000L;
        }

        if (limit > 0) {
            String key = ip + "|" + (path.startsWith("/api/v1/ai/") ? "ai" : path);
            Deque<Long> deque = buckets.computeIfAbsent(key, k -> new ArrayDeque<>());
            synchronized (deque) {
                while (!deque.isEmpty() && now - deque.peekFirst() > windowMs) deque.pollFirst();
                if (deque.size() >= limit) {
                    response.setStatus(429);
                    response.setContentType(MediaType.APPLICATION_JSON_VALUE);
                    response.setHeader("Retry-After", String.valueOf(windowMs / 1000));
                    response.getWriter().write("{\"status\":429,\"error\":\"Too Many Requests\",\"message\":\"Rate limit exceeded. Please try again later.\"}");
                    return;
                }
                deque.addLast(now);
            }
        }
        chain.doFilter(request, response);
    }

    private String clientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            // The trusted reverse proxy appends the address it saw last; earlier entries are
            // client-supplied and must not be used, otherwise rate limits can be bypassed.
            String[] parts = forwarded.split(",");
            for (int i = parts.length - 1; i >= 0; i--) {
                String candidate = parts[i].trim();
                if (!candidate.isEmpty()) return candidate;
            }
        }
        return request.getRemoteAddr();
    }
}
