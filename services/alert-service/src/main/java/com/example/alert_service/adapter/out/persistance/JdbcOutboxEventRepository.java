package com.example.alert_service.adapter.out.persistance;

import com.example.alert_service.application.port.out.OutboxEventRepository;
import com.example.alert_service.domain.model.OutboxEvent;
import com.example.event_contracts.EventEnvelope;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.ObjectMapper;

public class JdbcOutboxEventRepository implements OutboxEventRepository {

    private final ObjectMapper objectMapper;
    private final JdbcTemplate jdbcTemplate;

    public JdbcOutboxEventRepository(ObjectMapper objectMapper, JdbcTemplate jdbcTemplate) {
        this.objectMapper = objectMapper;
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public void append(EventEnvelope<?> event, String messageKey) {
        jdbcTemplate.update(
                """
                INSERT INTO alert_outbox (event_id, event_type, message_key, payload)
                VALUES (?, ?, ?, CAST(? AS jsonb))
                """, event.eventId(), event.eventType(), messageKey, objectMapper.writeValueAsString(event));
    }

    @Override
    public List<OutboxEvent> lockUnpublished(int batchSize) {
        return jdbcTemplate.query(
                """
                SELECT event_id, event_type, message_key, payload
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
                        resultSet.getString("payload")),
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
}
