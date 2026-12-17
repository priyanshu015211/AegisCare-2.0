-- Keep the original severity and escalation flag when a review is completed.
ALTER TABLE triage_sessions ADD COLUMN acknowledged_at TIMESTAMP WITH TIME ZONE;
ALTER TABLE triage_sessions ADD COLUMN acknowledged_by VARCHAR(36);
ALTER TABLE triage_sessions ADD COLUMN resolved_at TIMESTAMP WITH TIME ZONE;
ALTER TABLE triage_sessions ADD COLUMN resolved_by VARCHAR(36);
ALTER TABLE triage_sessions ADD CONSTRAINT fk_review_ack_user
    FOREIGN KEY (acknowledged_by) REFERENCES user_accounts(id);
ALTER TABLE triage_sessions ADD CONSTRAINT fk_review_resolution_user
    FOREIGN KEY (resolved_by) REFERENCES user_accounts(id);
CREATE INDEX idx_triage_hospital_review ON triage_sessions(hospital_id, status, risk_score);
