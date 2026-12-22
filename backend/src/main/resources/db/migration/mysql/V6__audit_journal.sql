CREATE TABLE audit_cursor (
    singleton INTEGER NOT NULL PRIMARY KEY,
    sequence_no BIGINT NOT NULL,
    head_mac VARCHAR(64) NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
INSERT INTO audit_cursor (singleton,sequence_no,head_mac) VALUES (1,0,'ROOT');
CREATE TABLE audit_events (
    sequence_no BIGINT NOT NULL PRIMARY KEY,
    occurred_ms BIGINT NOT NULL,
    actor_id VARCHAR(36) NOT NULL,
    site_id VARCHAR(255) NOT NULL,
    event_type VARCHAR(96) NOT NULL,
    object_id VARCHAR(255) NOT NULL,
    outcome VARCHAR(24) NOT NULL,
    event_mac VARCHAR(64) NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
CREATE INDEX idx_audit_site_seq ON audit_events(site_id, sequence_no);
