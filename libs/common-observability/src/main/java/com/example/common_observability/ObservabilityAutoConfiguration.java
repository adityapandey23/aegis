package com.example.common_observability;

import io.micrometer.tracing.Tracer;
import io.micrometer.tracing.handler.DefaultTracingObservationHandler;
import io.micrometer.tracing.propagation.Propagator;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.micrometer.tracing.autoconfigure.MicrometerTracingAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.core.annotation.Order;

/**
 * Ordered after the Tracer is defined (OpenTelemetry or no-op) and before Spring Boot's
 * {@link MicrometerTracingAutoConfiguration}, so our tracing handler replaces Boot's default one.
 */
@AutoConfiguration(
        afterName = {
            "org.springframework.boot.micrometer.tracing.opentelemetry.autoconfigure.OpenTelemetryTracingAutoConfiguration",
            "org.springframework.boot.micrometer.tracing.autoconfigure.NoopTracerAutoConfiguration"
        },
        before = MicrometerTracingAutoConfiguration.class)
public class ObservabilityAutoConfiguration {
    @Bean
    @ConditionalOnMissingBean
    TracePropagation tracePropagation(ObjectProvider<Tracer> tracer, ObjectProvider<Propagator> propagator) {
        return new TracePropagation(
                tracer.getIfAvailable(() -> Tracer.NOOP), propagator.getIfAvailable(() -> Propagator.NOOP));
    }

    /**
     * Replaces Boot's default tracing handler (Boot backs off because this bean exists), keeping the same
     * order so handler grouping is unchanged. See {@link UntracedScheduledTasksObservationHandler}.
     */
    @Bean
    @ConditionalOnBean(Tracer.class)
    @Order(MicrometerTracingAutoConfiguration.DEFAULT_TRACING_OBSERVATION_HANDLER_ORDER)
    DefaultTracingObservationHandler defaultTracingObservationHandler(Tracer tracer) {
        return new UntracedScheduledTasksObservationHandler(tracer);
    }
}
