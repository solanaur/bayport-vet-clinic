-- Permanent Unique Pet ID (BVC-PET-000001) and atomic sequence table.

SET @db := DATABASE();

SET @sql := IF(
  (SELECT COUNT(*) FROM information_schema.columns
    WHERE table_schema=@db AND table_name='pets' AND column_name='pet_code') > 0,
  'SELECT 1',
  'ALTER TABLE pets ADD COLUMN pet_code VARCHAR(32) NULL'
);
PREPARE _bp_stmt FROM @sql; EXECUTE _bp_stmt; DEALLOCATE PREPARE _bp_stmt;

SET @sql := IF(
  (SELECT COUNT(*) FROM information_schema.statistics
    WHERE table_schema=@db AND table_name='pets' AND index_name='uk_pets_pet_code') > 0,
  'SELECT 1',
  'CREATE UNIQUE INDEX uk_pets_pet_code ON pets (pet_code)'
);
PREPARE _bp_stmt FROM @sql; EXECUTE _bp_stmt; DEALLOCATE PREPARE _bp_stmt;

CREATE TABLE IF NOT EXISTS pet_code_sequence (
  id INT NOT NULL PRIMARY KEY,
  next_value BIGINT NOT NULL
);

INSERT INTO pet_code_sequence (id, next_value)
SELECT 1, 1 FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM pet_code_sequence WHERE id = 1);
