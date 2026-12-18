package com.example.transactions.tracing;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Lightweight W3C Trace Context support: continues an incoming {@code traceparent} (or starts a new
 * trace), echoes {@code traceparent}/{@code tracestate}/{@code X-Request-Id} on the response, puts
 * the trace id in the logging MDC and in error bodies, and writes an access log line.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class TraceContextFilter extends OncePerRequestFilter {

    public static final String TRACEPARENT = "traceparent";
    public static final String TRACESTATE = "tracestate";
    public static final String REQUEST_ID = "X-Request-Id";

    private static final Logger ACCESS_LOG = LoggerFactory.getLogger("access");
    private static final Pattern TRACEPARENT_PATTERN =
            Pattern.compile("^([0-9a-f]{2})-([0-9a-f]{32})-([0-9a-f]{16})-([0-9a-f]{2})$");
    private static final String ZERO_TRACE_ID = "0".repeat(32);
    private static final String ZERO_SPAN_ID = "0".repeat(16);
    private static final SecureRandom RANDOM = new SecureRandom();

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        long start = System.nanoTime();
        TraceContext trace = parse(request);
        request.setAttribute(TraceContext.ATTRIBUTE, trace);
        MDC.put("traceId", trace.traceId());
        MDC.put("requestId", trace.requestId());

        response.setHeader(TRACEPARENT, trace.traceparent());
        if (trace.traceState() != null) {
            response.setHeader(TRACESTATE, trace.traceState());
        }
        response.setHeader(REQUEST_ID, trace.requestId());
        try {
            chain.doFilter(request, response);
        } finally {
            String query = request.getQueryString();
            ACCESS_LOG.info("{} {}{} -> {} ({} ms) traceparent={}", request.getMethod(), request.getRequestURI(),
                    query == null ? "" : "?" + query, response.getStatus(),
                    (System.nanoTime() - start) / 1_000_000, trace.traceparent());
            MDC.remove("traceId");
            MDC.remove("requestId");
        }
    }

    private static TraceContext parse(HttpServletRequest request) {
        String traceId = null;
        String flags = "01";
        String header = request.getHeader(TRACEPARENT);
        if (header != null) {
            Matcher m = TRACEPARENT_PATTERN.matcher(header.trim().toLowerCase());
            if (m.matches() && !"ff".equals(m.group(1))
                    && !ZERO_TRACE_ID.equals(m.group(2)) && !ZERO_SPAN_ID.equals(m.group(3))) {
                traceId = m.group(2);
                flags = m.group(4);
            }
        }
        String traceState = traceId != null ? request.getHeader(TRACESTATE) : null;
        if (traceId == null) {
            traceId = randomHex(16);
        }
        String requestId = request.getHeader(REQUEST_ID);
        if (requestId == null || requestId.isBlank() || requestId.length() > 128) {
            requestId = UUID.randomUUID().toString();
        }
        return new TraceContext(traceId, randomHex(8), flags, traceState, requestId);
    }

    private static String randomHex(int bytes) {
        byte[] buffer = new byte[bytes];
        RANDOM.nextBytes(buffer);
        return HexFormat.of().formatHex(buffer);
    }
}
