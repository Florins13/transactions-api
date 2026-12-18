package com.example.transactions.tracing;

import jakarta.servlet.http.HttpServletRequest;

/** Per-request W3C trace context (https://www.w3.org/TR/trace-context/), stored as a request attribute. */
public final class TraceContext {

    static final String ATTRIBUTE = TraceContext.class.getName();

    private final String traceId;
    private final String spanId;
    private final String flags;
    private final String traceState;
    private final String requestId;

    TraceContext(String traceId, String spanId, String flags, String traceState, String requestId) {
        this.traceId = traceId;
        this.spanId = spanId;
        this.flags = flags;
        this.traceState = traceState;
        this.requestId = requestId;
    }

    /** The trace context of the given request, or {@code null} if the filter did not run. */
    public static TraceContext of(HttpServletRequest request) {
        return (TraceContext) request.getAttribute(ATTRIBUTE);
    }

    public String traceId() {
        return traceId;
    }

    public String spanId() {
        return spanId;
    }

    public String flags() {
        return flags;
    }

    public String traceState() {
        return traceState;
    }

    public String requestId() {
        return requestId;
    }

    public String traceparent() {
        return "00-" + traceId + "-" + spanId + "-" + flags;
    }
}
