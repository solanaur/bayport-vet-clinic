CREATE TABLE IF NOT EXISTS pet_field_changes (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    pet_id BIGINT NOT NULL,
    batch_id VARCHAR(36) NOT NULL,
    changed_at TIMESTAMP NOT NULL,
    changed_by VARCHAR(100) NULL,
    changed_by_user_id BIGINT NULL,
    field_name VARCHAR(64) NOT NULL,
    old_value TEXT NULL,
    new_value TEXT NULL,
    INDEX idx_pet_field_changes_pet_id (pet_id),
    INDEX idx_pet_field_changes_batch (batch_id)
);
