package com.example.common_observability;

import io.micrometer.tracing.Span;
import io.micrometer.tracing.TraceContext;
import io.micrometer.tracing.Tracer;
import io.micrometer.tracing.propagation.Propagator;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Carries a trace across an asynchronous gap that tracing instrumentation can't see, most importantly
 * the transactional outbox: the event is written inside the consumer's trace, but published later by a
 * scheduler. Capture the context when writing the outbox row, then continue it when relaying.
 *
 * <p>Falls back to no-ops when tracing is disabled, so callers never need to check.
 */
public class TracePropagation {
    private final Tracer tracer;
    private final Propagator propagator;

    public TracePropagation(Tracer tracer, Propagator propagator) {
        this.tracer = tracer;
        this.propagator = propagator;
    }

    /** @return the current trace context as W3C headers (e.g. {@code traceparent}); empty if there is none */
    public Map<String, String> captureCurrent() {
        TraceContext context = tracer.currentTraceContext().context();
        if (context == null) {
            return Map.of();
        }
        Map<String, String> headers = new HashMap<>();
        propagator.inject(context, headers, Map::put);
        return headers;
    }

    /**
     * Runs {@code action} in a new span that is a child of the captured context (or a new trace if
     * {@code headers} is empty). Instrumented calls made inside (e.g. KafkaTemplate sends) join this trace.
     */
    public <T> T continueTrace(Map<String, String> headers, String spanName, Supplier<T> action) {
        // No saved context: explicitly start a new trace rather than attaching to whatever is current.
        Span.Builder builder = headers == null || headers.isEmpty()
                ? tracer.spanBuilder().setNoParent()
                : propagator.extract(headers, Map::get);
        Span span = builder.name(spanName).start();
        try (Tracer.SpanInScope ignored = tracer.withSpan(span)) {
            return action.get();
        } catch (RuntimeException exception) {
            span.error(exception);
            throw exception;
        } finally {
            span.end();
        }
    }

    public void continueTrace(Map<String, String> headers, String spanName, Runnable action) {
        continueTrace(headers, spanName, () -> {
            action.run();
            return null;
        });
    }
}
