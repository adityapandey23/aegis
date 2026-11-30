package com.example.alert_service.application.port.out;

import com.example.alert_service.domain.model.Alert;
import java.util.Optional;

public interface AlertRepository {
    /** @return true if this occurrence was not known before and has been inserted */
    boolean insertIfAbsent(Alert alert);

    /**
     * Atomically moves an existing occurrence from FIRING to RESOLVED.
     *
     * @return the stored alert after the transition, or empty if it was unknown or already resolved
     */
    Optional<Alert> resolveIfFiring(Alert resolved);
}
