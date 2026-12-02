-- Widen clinical notes. Existing shorter values stay. Nulls stay null.
-- Same TEXT mapping already used by sales.note.

ALTER TABLE procedures MODIFY COLUMN notes TEXT NULL;
ALTER TABLE pet_medical_records MODIFY COLUMN description TEXT NULL;
ALTER TABLE pet_medical_records MODIFY COLUMN diagnosis TEXT NULL;
ALTER TABLE pet_medical_records MODIFY COLUMN treatment_plan TEXT NULL;
ALTER TABLE pet_medical_records MODIFY COLUMN test_results TEXT NULL;
