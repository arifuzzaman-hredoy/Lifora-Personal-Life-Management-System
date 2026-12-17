package com.lifora.api.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.UUID;

public class RequestLoggingFilter extends OncePerRequestFilter {
    private static final Logger log = LoggerFactory.getLogger(RequestLoggingFilter.class);

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String requestId = request.getHeader("X-Request-Id");
        if (requestId == null || !requestId.matches("[A-Za-z0-9._-]{1,64}")) {
            requestId = UUID.randomUUID().toString().substring(0, 8);
        }
        MDC.put("requestId", requestId);
        response.setHeader("X-Request-Id", requestId);
        long start = System.currentTimeMillis();
        try {
            chain.doFilter(request, response);
        } finally {
            long duration = System.currentTimeMillis() - start;
            String path = request.getRequestURI();
            if (!path.startsWith("/actuator")) {
                int status = response.getStatus();
                if (status >= 500) {
                    log.warn("http_request_failed method={} path={} status={} durationMs={}", request.getMethod(), path, status, duration);
                } else if (duration > 2000) {
                    log.warn("http_slow_request method={} path={} status={} durationMs={}", request.getMethod(), path, status, duration);
                } else {
                    log.info("http_request method={} path={} status={} durationMs={}", request.getMethod(), path, status, duration);
                }
            }
            MDC.remove("requestId");
        }
    }
}
