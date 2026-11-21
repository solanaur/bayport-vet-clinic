-- Puts the five clinical columns back to VARCHAR(255).
-- Do not run this after a note longer than 255 characters has been saved.
-- Strict MySQL rejects the change instead of cutting the text off.

ALTER TABLE procedures MODIFY COLUMN notes VARCHAR(255) NULL;
ALTER TABLE pet_medical_records MODIFY COLUMN description VARCHAR(255) NULL;
ALTER TABLE pet_medical_records MODIFY COLUMN diagnosis VARCHAR(255) NULL;
ALTER TABLE pet_medical_records MODIFY COLUMN treatment_plan VARCHAR(255) NULL;
ALTER TABLE pet_medical_records MODIFY COLUMN test_results VARCHAR(255) NULL;
