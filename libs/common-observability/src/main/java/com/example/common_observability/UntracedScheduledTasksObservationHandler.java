package com.example.common_observability;

import io.micrometer.observation.Observation;
import io.micrometer.tracing.Tracer;
import io.micrometer.tracing.handler.DefaultTracingObservationHandler;
import org.springframework.scheduling.support.ScheduledTaskObservationContext;

/**
 * Spring's default tracing handler, except that {@code @Scheduled} runs don't create spans.
 *
 * <p>Pollers such as the outbox relay run every few hundred ms; a trace per run would bury the real
 * traces in empty ones. Only tracing is skipped: the metrics handler still records the
 * {@code tasks.scheduled.execution} timer (run count, duration, failures). Work a poller does on behalf
 * of a request is traced explicitly via {@link TracePropagation}.
 *
 * <p>Why scheduled runs are still "handled" rather than unsupported: with tracing on, Spring wraps the
 * metrics handler in a tracing-aware one that <em>requires</em> a {@code TracingContext} on every
 * observation and throws without it, so the timer would never be recorded. We attach an empty
 * TracingContext (no span), which the wrapper accepts, and otherwise do nothing.
 */
public class UntracedScheduledTasksObservationHandler extends DefaultTracingObservationHandler {
    public UntracedScheduledTasksObservationHandler(Tracer tracer) {
        super(tracer);
    }

    private static boolean isScheduledTask(Observation.Context context) {
        return context instanceof ScheduledTaskObservationContext;
    }

    @Override
    public void onStart(Observation.Context context) {
        if (isScheduledTask(context)) {
            getTracingContext(context); // creates the empty TracingContext; deliberately no span
            return;
        }
        super.onStart(context);
    }

    @Override
    public void onStop(Observation.Context context) {
        if (!isScheduledTask(context)) {
            super.onStop(context);
        }
    }

    @Override
    public void onError(Observation.Context context) {
        if (!isScheduledTask(context)) {
            super.onError(context);
        }
    }

    @Override
    public void onEvent(Observation.Event event, Observation.Context context) {
        if (!isScheduledTask(context)) {
            super.onEvent(event, context);
        }
    }

    @Override
    public void onScopeOpened(Observation.Context context) {
        if (!isScheduledTask(context)) {
            super.onScopeOpened(context);
        }
    }

    @Override
    public void onScopeClosed(Observation.Context context) {
        if (!isScheduledTask(context)) {
            super.onScopeClosed(context);
        }
    }

    @Override
    public void onScopeReset(Observation.Context context) {
        if (!isScheduledTask(context)) {
            super.onScopeReset(context);
        }
    }
}
