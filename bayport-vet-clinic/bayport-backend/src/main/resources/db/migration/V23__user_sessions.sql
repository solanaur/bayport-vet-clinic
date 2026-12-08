-- Active login sessions for admin "Access & Devices" (Netflix-style).
CREATE TABLE IF NOT EXISTS user_sessions (
  id BIGINT NOT NULL AUTO_INCREMENT,
  session_key VARCHAR(64) NOT NULL,
  user_id BIGINT NOT NULL,
  device_label VARCHAR(160) NOT NULL,
  user_agent VARCHAR(512) NULL,
  ip_address VARCHAR(64) NULL,
  client_device_id VARCHAR(80) NULL,
  created_at DATETIME(6) NOT NULL,
  last_seen_at DATETIME(6) NOT NULL,
  revoked_at DATETIME(6) NULL,
  revoke_reason VARCHAR(80) NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_user_sessions_key (session_key),
  KEY idx_user_sessions_user_active (user_id, revoked_at),
  KEY idx_user_sessions_last_seen (last_seen_at),
  CONSTRAINT fk_user_sessions_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
);
