ALTER TABLE user_accounts ADD COLUMN session_version BIGINT DEFAULT 0 NOT NULL;
ALTER TABLE user_accounts ADD COLUMN pending_invite BOOLEAN DEFAULT FALSE NOT NULL;
ALTER TABLE user_accounts ADD COLUMN verified_ms BIGINT;
ALTER TABLE user_accounts ADD COLUMN authenticator VARCHAR(512);
ALTER TABLE user_accounts ADD COLUMN last_step BIGINT DEFAULT -1 NOT NULL;

CREATE TABLE access_tickets (
    account_id VARCHAR(36) NOT NULL PRIMARY KEY,
    code_digest VARCHAR(64) NOT NULL UNIQUE,
    purpose VARCHAR(24) NOT NULL,
    expires_ms BIGINT NOT NULL,
    setup_cipher VARCHAR(512),
    CONSTRAINT fk_ticket_account FOREIGN KEY (account_id) REFERENCES user_accounts(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
CREATE TABLE recovery_keys (
    account_id VARCHAR(36) NOT NULL,
    code_digest VARCHAR(64) NOT NULL,
    PRIMARY KEY(account_id, code_digest),
    CONSTRAINT fk_recovery_account FOREIGN KEY (account_id) REFERENCES user_accounts(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
CREATE TABLE access_guards (
    guard_name VARCHAR(24) NOT NULL PRIMARY KEY,
    marker INTEGER NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
INSERT INTO access_guards (guard_name,marker) VALUES ('provision',0), ('rate',0);
CREATE TABLE attempt_counters (
    bucket VARCHAR(64) NOT NULL PRIMARY KEY,
    attempts INTEGER NOT NULL,
    expires_ms BIGINT NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
CREATE INDEX idx_attempt_expiry ON attempt_counters(expires_ms);
