package com.example.alert_service.adapter.out.persistance;

import com.example.alert_service.application.port.out.AlertRepository;
import com.example.alert_service.domain.model.Alert;
import com.example.alert_service.domain.model.AlertStatus;
import com.example.alert_service.domain.model.Severity;
import java.sql.Timestamp;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

public class JdbcAlertRepository implements AlertRepository {
    private static final TypeReference<Map<String, String>> LABELS_TYPE = new TypeReference<>() {};

    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper;
    private final RowMapper<Alert> rowMapper;

    public JdbcAlertRepository(JdbcTemplate jdbcTemplate, ObjectMapper objectMapper) {
        this.jdbcTemplate = jdbcTemplate;
        this.objectMapper = objectMapper;
        this.rowMapper = (rs, rowNum) -> new Alert(
                rs.getObject("id", UUID.class),
                rs.getString("source"),
                rs.getString("source_alert_id"),
                rs.getString("occurrence_key"),
                AlertStatus.valueOf(rs.getString("status")),
                Severity.valueOf(rs.getString("severity")),
                rs.getString("name"),
                rs.getString("environment"),
                rs.getString("service"),
                rs.getString("resource"),
                objectMapper.readValue(rs.getString("labels"), LABELS_TYPE),
                rs.getTimestamp("starts_at").toInstant(),
                rs.getTimestamp("ends_at") == null
                        ? null
                        : rs.getTimestamp("ends_at").toInstant());
    }

    @Override
    public boolean insertIfAbsent(Alert alert) {
        return jdbcTemplate.update(
                        """
                INSERT INTO alerts (
                    id, source, source_alert_id, occurrence_key,
                    status, severity, name, environment, service, resource,
                    labels, starts_at, ends_at
                )
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, CAST(? AS jsonb), ?, ?)
                ON CONFLICT (source, source_alert_id, occurrence_key) DO NOTHING
                """,
                        alert.id(),
                        alert.source(),
                        alert.sourceAlertId(),
                        alert.occurrenceKey(),
                        alert.status().name(),
                        alert.severity().name(),
                        alert.name(),
                        alert.environment(),
                        alert.service(),
                        alert.resource(),
                        objectMapper.writeValueAsString(alert.labels()),
                        Timestamp.from(alert.startsAt()),
                        alert.endsAt() == null ? null : Timestamp.from(alert.endsAt()))
                == 1;
    }

    @Override
    public Optional<Alert> resolveIfFiring(Alert resolved) {
        List<Alert> updated = jdbcTemplate.query(
                """
                UPDATE alerts
                SET status = 'RESOLVED',
                    ends_at = COALESCE(?, now()),
                    updated_at = now()
                WHERE source = ?
                  AND source_alert_id = ?
                  AND occurrence_key = ?
                  AND status = 'FIRING'
                RETURNING *
                """,
                rowMapper,
                resolved.endsAt() == null ? null : Timestamp.from(resolved.endsAt()),
                resolved.source(),
                resolved.sourceAlertId(),
                resolved.occurrenceKey());
        return updated.stream().findFirst();
    }
}
