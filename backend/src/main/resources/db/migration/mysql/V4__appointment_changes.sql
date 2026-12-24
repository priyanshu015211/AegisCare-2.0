CREATE TABLE appointment_changes (
    id VARCHAR(36) NOT NULL PRIMARY KEY,
    appointment_id VARCHAR(255) NOT NULL,
    actor_id VARCHAR(36) NOT NULL,
    previous_status VARCHAR(24) NOT NULL,
    next_status VARCHAR(24) NOT NULL,
    reason VARCHAR(32) NOT NULL,
    changed_ms BIGINT NOT NULL,
    CONSTRAINT fk_visit_change FOREIGN KEY (appointment_id) REFERENCES appointments(id),
    CONSTRAINT fk_visit_actor FOREIGN KEY (actor_id) REFERENCES user_accounts(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
CREATE INDEX idx_visit_change_time ON appointment_changes(appointment_id, changed_ms);
