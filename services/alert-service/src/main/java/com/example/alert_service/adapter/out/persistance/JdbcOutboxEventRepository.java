package com.example.alert_service.adapter.out.persistance;

import com.example.alert_service.application.port.out.OutboxEventRepository;
import com.example.alert_service.domain.model.OutboxBacklog;
import com.example.alert_service.domain.model.OutboxEvent;
import com.example.common_observability.TracePropagation;
import com.example.event_contracts.EventEnvelope;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

public class JdbcOutboxEventRepository implements OutboxEventRepository {
    private static final TypeReference<Map<String, String>> HEADERS_TYPE = new TypeReference<>() {};

    private final ObjectMapper objectMapper;
    private final JdbcTemplate jdbcTemplate;
    private final TracePropagation tracePropagation;

    public JdbcOutboxEventRepository(
            ObjectMapper objectMapper, JdbcTemplate jdbcTemplate, TracePropagation tracePropagation) {
        this.objectMapper = objectMapper;
        this.jdbcTemplate = jdbcTemplate;
        this.tracePropagation = tracePropagation;
    }

    @Override
    public void append(EventEnvelope<?> event, String messageKey) {
        jdbcTemplate.update(
                """
                INSERT INTO alert_outbox (event_id, event_type, message_key, payload, trace_headers)
                VALUES (?, ?, ?, CAST(? AS jsonb), CAST(? AS jsonb))
                """,
                event.eventId(),
                event.eventType(),
                messageKey,
                objectMapper.writeValueAsString(event),
                objectMapper.writeValueAsString(tracePropagation.captureCurrent()));
    }

    @Override
    public List<OutboxEvent> lockUnpublished(int batchSize) {
        return jdbcTemplate.query(
                """
                SELECT event_id, event_type, message_key, payload, trace_headers
                FROM alert_outbox
                WHERE published_at IS NULL
                ORDER BY created_at, event_id
                LIMIT ?
                FOR UPDATE SKIP LOCKED
                """,
                (resultSet, rowNum) -> new OutboxEvent(
                        resultSet.getObject("event_id", UUID.class),
                        resultSet.getString("event_type"),
                        resultSet.getString("message_key"),
                        resultSet.getString("payload"),
                        objectMapper.readValue(resultSet.getString("trace_headers"), HEADERS_TYPE)),
                batchSize);
    }

    @Override
    public void markAsPublished(UUID eventId) {
        jdbcTemplate.update("""
                UPDATE alert_outbox
                SET published_at = now()
                WHERE event_id = ?
                  AND published_at IS NULL
                """, eventId);
    }

    @Override
    public int deletePublishedBefore(Instant cutoff) {
        return jdbcTemplate.update("""
                DELETE FROM alert_outbox
                WHERE published_at IS NOT NULL
                  AND published_at < ?
                """, Timestamp.from(cutoff));
    }

    @Override
    public OutboxBacklog backlog() {
        // Served by the partial index on unpublished rows, so this stays cheap however big the table gets.
        return jdbcTemplate.queryForObject("""
                SELECT count(*) AS pending, min(created_at) AS oldest
                FROM alert_outbox
                WHERE published_at IS NULL
                """, (resultSet, rowNum) -> {
            Timestamp oldest = resultSet.getTimestamp("oldest");
            return new OutboxBacklog(resultSet.getLong("pending"), oldest == null ? null : oldest.toInstant());
        });
    }
}
