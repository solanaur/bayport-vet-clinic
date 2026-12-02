-- Read-only report. Every statement is a SELECT. This file does not change rows.
-- Run against a copy of the clinic database after the baseline and V14-V18.
-- Results are counts and ids only. Do not add owner names, pet names, emails, or passwords.
-- pets.assigned_veterinarian_id is users.id in the entity. It is not a doctors.id.
-- A missing parent blocks a foreign key. A soft-deleted parent is reported separately.

SELECT check_name, row_count
FROM (
  SELECT 'pets.owner_id missing owner' AS check_name, COUNT(*) AS row_count
  FROM pets p
  LEFT JOIN owners o ON o.id = p.owner_id
  WHERE p.owner_id IS NOT NULL AND o.id IS NULL

  UNION ALL
  SELECT 'pets.owner_id owner soft-deleted', COUNT(*)
  FROM pets p
  JOIN owners o ON o.id = p.owner_id
  WHERE o.deleted = 1

  UNION ALL
  SELECT 'pets.assigned_veterinarian_id missing user', COUNT(*)
  FROM pets p
  LEFT JOIN users u ON u.id = p.assigned_veterinarian_id
  WHERE p.assigned_veterinarian_id IS NOT NULL AND u.id IS NULL

  UNION ALL
  SELECT 'pets.assigned_veterinarian_id set', COUNT(*)
  FROM pets
  WHERE assigned_veterinarian_id IS NOT NULL

  UNION ALL
  SELECT 'pets.assigned_veterinarian_id not in doctors (informational)', COUNT(*)
  FROM pets p
  LEFT JOIN doctors d ON d.id = p.assigned_veterinarian_id
  WHERE p.assigned_veterinarian_id IS NOT NULL AND d.id IS NULL

  UNION ALL
  SELECT 'appointments.pet_id missing pet', COUNT(*)
  FROM appointments a
  LEFT JOIN pets p ON p.id = a.pet_id
  WHERE a.pet_id IS NOT NULL AND p.id IS NULL

  UNION ALL
  SELECT 'appointments.pet_id pet soft-deleted', COUNT(*)
  FROM appointments a
  JOIN pets p ON p.id = a.pet_id
  WHERE p.deleted = 1

  UNION ALL
  SELECT 'consultations.pet_id missing pet', COUNT(*)
  FROM consultations c
  LEFT JOIN pets p ON p.id = c.pet_id
  WHERE c.pet_id IS NOT NULL AND p.id IS NULL

  UNION ALL
  SELECT 'consultations.appointment_id missing appointment', COUNT(*)
  FROM consultations c
  LEFT JOIN appointments a ON a.id = c.appointment_id
  WHERE c.appointment_id IS NOT NULL AND a.id IS NULL

  UNION ALL
  SELECT 'procedures.pet_id missing pet', COUNT(*)
  FROM procedures pr
  LEFT JOIN pets p ON p.id = pr.pet_id
  WHERE pr.pet_id IS NOT NULL AND p.id IS NULL

  UNION ALL
  SELECT 'procedures.consultation_id missing consultation', COUNT(*)
  FROM procedures pr
  LEFT JOIN consultations c ON c.id = pr.consultation_id
  WHERE pr.consultation_id IS NOT NULL AND c.id IS NULL

  UNION ALL
  SELECT 'prescriptions.pet_id missing pet', COUNT(*)
  FROM prescriptions rx
  LEFT JOIN pets p ON p.id = rx.pet_id
  WHERE rx.pet_id IS NOT NULL AND p.id IS NULL

  UNION ALL
  SELECT 'billing_records.pet_id missing pet', COUNT(*)
  FROM billing_records b
  LEFT JOIN pets p ON p.id = b.pet_id
  WHERE b.pet_id IS NOT NULL AND p.id IS NULL

  UNION ALL
  SELECT 'billing_records.owner_id missing owner', COUNT(*)
  FROM billing_records b
  LEFT JOIN owners o ON o.id = b.owner_id
  WHERE b.owner_id IS NOT NULL AND o.id IS NULL

  UNION ALL
  SELECT 'billing_records.consultation_id missing consultation', COUNT(*)
  FROM billing_records b
  LEFT JOIN consultations c ON c.id = b.consultation_id
  WHERE b.consultation_id IS NOT NULL AND c.id IS NULL

  UNION ALL
  SELECT 'billing_lines.consultation_id missing consultation', COUNT(*)
  FROM billing_lines bl
  LEFT JOIN consultations c ON c.id = bl.consultation_id
  WHERE bl.consultation_id IS NOT NULL AND c.id IS NULL

  UNION ALL
  SELECT 'billing_lines.procedure_id missing procedure', COUNT(*)
  FROM billing_lines bl
  LEFT JOIN procedures pr ON pr.id = bl.procedure_id
  WHERE bl.procedure_id IS NOT NULL AND pr.id IS NULL

  UNION ALL
  SELECT 'sales.billing_id missing billing_record', COUNT(*)
  FROM sales s
  LEFT JOIN billing_records b ON b.id = s.billing_id
  WHERE s.billing_id IS NOT NULL AND b.id IS NULL

  UNION ALL
  SELECT 'sales.pet_id missing pet', COUNT(*)
  FROM sales s
  LEFT JOIN pets p ON p.id = s.pet_id
  WHERE s.pet_id IS NOT NULL AND p.id IS NULL

  UNION ALL
  SELECT 'reminder.pet_id missing pet', COUNT(*)
  FROM reminder r
  LEFT JOIN pets p ON p.id = r.pet_id
  WHERE r.pet_id IS NOT NULL AND p.id IS NULL

  UNION ALL
  SELECT 'reminder.owner_id missing owner', COUNT(*)
  FROM reminder r
  LEFT JOIN owners o ON o.id = r.owner_id
  WHERE r.owner_id IS NOT NULL AND o.id IS NULL

  UNION ALL
  SELECT 'pet_medical_records.pet_id missing pet', COUNT(*)
  FROM pet_medical_records m
  LEFT JOIN pets p ON p.id = m.pet_id
  WHERE m.pet_id IS NOT NULL AND p.id IS NULL

  UNION ALL
  SELECT 'notifications.user_id missing user', COUNT(*)
  FROM notifications n
  LEFT JOIN users u ON u.id = n.user_id
  WHERE n.user_id IS NOT NULL AND u.id IS NULL

  UNION ALL
  SELECT 'duplicate appointments.code groups', COUNT(*)
  FROM (
    SELECT code FROM appointments
    WHERE code IS NOT NULL AND TRIM(code) <> ''
    GROUP BY code HAVING COUNT(*) > 1
  ) d

  UNION ALL
  SELECT 'duplicate pets.microchip groups', COUNT(*)
  FROM (
    SELECT microchip FROM pets
    WHERE microchip IS NOT NULL AND TRIM(microchip) <> ''
    GROUP BY microchip HAVING COUNT(*) > 1
  ) d

  UNION ALL
  SELECT 'duplicate doctors.license_no groups', COUNT(*)
  FROM (
    SELECT license_no FROM doctors
    WHERE license_no IS NOT NULL AND TRIM(license_no) <> ''
    GROUP BY license_no HAVING COUNT(*) > 1
  ) d

  UNION ALL
  SELECT 'duplicate users.email groups', COUNT(*)
  FROM (
    SELECT email FROM users
    WHERE email IS NOT NULL AND TRIM(email) <> ''
    GROUP BY email HAVING COUNT(*) > 1
  ) d

  UNION ALL
  SELECT 'double-booked vet slots', COUNT(*)
  FROM (
    SELECT vet, `date`, time FROM appointments
    WHERE `date` IS NOT NULL AND time IS NOT NULL
      AND (status IS NULL OR status <> 'Cancelled')
      AND (deleted IS NULL OR deleted = 0)
    GROUP BY vet, `date`, time
    HAVING COUNT(*) > 1
  ) d

  UNION ALL
  SELECT 'inventory_items.quantity negative', COUNT(*)
  FROM inventory_items
  WHERE quantity < 0

  UNION ALL
  SELECT 'users.password not bcrypt', COUNT(*)
  FROM users
  WHERE password IS NOT NULL AND TRIM(password) <> ''
    AND password NOT LIKE '$2a$%'
    AND password NOT LIKE '$2b$%'
    AND password NOT LIKE '$2y$%'

  UNION ALL
  SELECT 'users.password_hash not bcrypt', COUNT(*)
  FROM users
  WHERE password_hash IS NOT NULL AND TRIM(password_hash) <> ''
    AND password_hash NOT LIKE '$2a$%'
    AND password_hash NOT LIKE '$2b$%'
    AND password_hash NOT LIKE '$2y$%'

  UNION ALL
  SELECT 'billing amount mismatch', COUNT(*)
  FROM billing_records
  WHERE amount IS NOT NULL
    AND subtotal_amount IS NOT NULL
    AND discount_amount IS NOT NULL
    AND amount <> (subtotal_amount - discount_amount)

  UNION ALL
  SELECT 'billing amount incomplete', COUNT(*)
  FROM billing_records
  WHERE amount IS NULL OR subtotal_amount IS NULL OR discount_amount IS NULL
) checks
ORDER BY check_name;
