package com.example.common_observability;

import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.boot.EnvironmentPostProcessor;
import org.springframework.boot.SpringApplication;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;

/**
 * Platform-wide observability defaults for every Aegis service.
 *
 * <p>Added with the <em>lowest</em> precedence, so any service's application.properties, environment
 * variable (e.g. {@code MANAGEMENT_TRACING_SAMPLING_PROBABILITY}) or command-line flag overrides them.
 */
public class ObservabilityDefaultsEnvironmentPostProcessor implements EnvironmentPostProcessor {
    static final String PROPERTY_SOURCE_NAME = "aegisObservabilityDefaults";

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        Map<String, Object> defaults = new LinkedHashMap<>();

        // Propagate W3C traceparent through Kafka record headers (producer + consumer spans).
        defaults.put("spring.kafka.template.observation-enabled", true);
        defaults.put("spring.kafka.listener.observation-enabled", true);

        // Sample everything locally; lower this in AWS (e.g. 0.1) via env var.
        defaults.put("management.tracing.sampling.probability", 1.0);

        // Local Jaeger (docker-compose). In AWS point this at the ADOT collector sidecar.
        defaults.put(
                "management.opentelemetry.tracing.export.otlp.endpoint",
                "${OTEL_EXPORTER_OTLP_TRACES_ENDPOINT:http://localhost:4318/v1/traces}");

        // Metrics: push OTLP to local Prometheus (docker-compose). In AWS point this at the ADOT collector.
        // OTLP export is already on by default. Don't set management.otlp.metrics.export.enabled=true here:
        // being exporter-specific, it would beat management.defaults.metrics.export.enabled=false, which is
        // how tests (and anyone wanting to switch all metric export off) disable it.
        defaults.put(
                "management.otlp.metrics.export.url",
                "${OTEL_EXPORTER_OTLP_METRICS_ENDPOINT:http://localhost:9090/api/v1/otlp/v1/metrics}");
        // Push every 15s locally so changes show up quickly (Spring's default is 1m).
        defaults.put("management.otlp.metrics.export.step", "15s");

        // Identity attached to every metric and span. service.name defaults to spring.application.name;
        // service.instance.id must differ per running process, otherwise two instances of the same
        // service would write to the same series and overwrite each other.
        defaults.put("management.opentelemetry.resource-attributes[service.instance.id]", "${random.uuid}");

        environment.getPropertySources().addLast(new MapPropertySource(PROPERTY_SOURCE_NAME, defaults));
    }
}
