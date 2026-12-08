package com.bayport.service;

import com.bayport.entity.Pet;
import com.bayport.entity.PetFieldChange;
import com.bayport.entity.User;
import com.bayport.repository.PetFieldChangeRepository;
import com.bayport.repository.UserRepository;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

@Service
public class PetChangeHistoryService {

    private final PetFieldChangeRepository petFieldChangeRepository;
    private final UserRepository userRepository;

    public PetChangeHistoryService(PetFieldChangeRepository petFieldChangeRepository,
                                   UserRepository userRepository) {
        this.petFieldChangeRepository = petFieldChangeRepository;
        this.userRepository = userRepository;
    }

    /** Snapshot scalar fields before applyPetScalars mutates the managed entity. */
    public Map<String, String> snapshot(Pet pet) {
        Map<String, String> values = new LinkedHashMap<>();
        if (pet == null) {
            return values;
        }
        values.put("name", str(pet.getName()));
        values.put("species", str(pet.getSpecies()));
        values.put("breed", str(pet.getBreed()));
        values.put("gender", str(pet.getGender()));
        values.put("age", str(pet.getAge()));
        values.put("ageDisplay", str(pet.getAgeDisplay()));
        values.put("microchip", str(pet.getMicrochip()));
        values.put("color", str(pet.getColor()));
        values.put("weight", str(pet.getWeight()));
        values.put("dateOfBirth", str(pet.getDateOfBirth()));
        values.put("owner", str(pet.getOwner()));
        values.put("ownerId", str(pet.getOwnerId()));
        values.put("address", str(pet.getAddress()));
        values.put("federation", str(pet.getFederation()));
        values.put("photo", normalizePhoto(pet.getPhoto()));
        values.put("lastVaccinationDate", str(pet.getLastVaccinationDate()));
        values.put("lastVaccinationPlace", str(pet.getLastVaccinationPlace()));
        values.put("lastVaccinationVet", str(pet.getLastVaccinationVet()));
        values.put("allergies", str(pet.getAllergies()));
        values.put("chronicConditions", str(pet.getChronicConditions()));
        values.put("knownMedications", str(pet.getKnownMedications()));
        values.put("assignedVeterinarianId", str(pet.getAssignedVeterinarianId()));
        values.put("recordStatus", str(pet.getRecordStatus()));
        return values;
    }

    @Transactional
    public List<PetFieldChange> recordDiff(Long petId, Map<String, String> before, Pet afterPet) {
        if (petId == null || before == null || afterPet == null) {
            return List.of();
        }
        Map<String, String> after = snapshot(afterPet);
        List<PetFieldChange> rows = new ArrayList<>();
        String batchId = UUID.randomUUID().toString();
        LocalDateTime now = LocalDateTime.now();
        String username = null;
        Long userId = null;
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.isAuthenticated() && !"anonymousUser".equals(auth.getName())) {
            username = auth.getName();
            User user = userRepository.findByUsername(username).orElse(null);
            if (user != null) {
                userId = user.getId();
            }
        }

        for (Map.Entry<String, String> entry : after.entrySet()) {
            String field = entry.getKey();
            String newVal = entry.getValue();
            String oldVal = before.getOrDefault(field, "");
            if (Objects.equals(nullToEmpty(oldVal), nullToEmpty(newVal))) {
                continue;
            }
            PetFieldChange change = new PetFieldChange();
            change.setPetId(petId);
            change.setBatchId(batchId);
            change.setChangedAt(now);
            change.setChangedBy(username);
            change.setChangedByUserId(userId);
            change.setFieldName(field);
            change.setOldValue(displayValue(field, oldVal));
            change.setNewValue(displayValue(field, newVal));
            rows.add(change);
        }

        if (!rows.isEmpty()) {
            return petFieldChangeRepository.saveAll(rows);
        }
        return rows;
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listGroupedForPet(Long petId) {
        List<PetFieldChange> rows = petFieldChangeRepository.findByPetIdOrderByChangedAtDescIdDesc(petId);
        Map<String, Map<String, Object>> batches = new LinkedHashMap<>();
        for (PetFieldChange row : rows) {
            Map<String, Object> batch = batches.computeIfAbsent(row.getBatchId(), id -> {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("batchId", id);
                m.put("changedAt", row.getChangedAt());
                m.put("changedBy", row.getChangedBy() != null ? row.getChangedBy() : "unknown");
                m.put("changes", new ArrayList<Map<String, String>>());
                return m;
            });
            @SuppressWarnings("unchecked")
            List<Map<String, String>> changes = (List<Map<String, String>>) batch.get("changes");
            Map<String, String> field = new LinkedHashMap<>();
            field.put("field", row.getFieldName());
            field.put("label", fieldLabel(row.getFieldName()));
            field.put("oldValue", blankAsEmpty(row.getOldValue()));
            field.put("newValue", blankAsEmpty(row.getNewValue()));
            changes.add(field);
        }
        return new ArrayList<>(batches.values());
    }

    private static String fieldLabel(String field) {
        return switch (field) {
            case "name" -> "Name";
            case "species" -> "Species";
            case "breed" -> "Breed";
            case "gender" -> "Gender";
            case "age" -> "Age";
            case "ageDisplay" -> "Age display";
            case "microchip" -> "Microchip";
            case "color" -> "Color";
            case "weight" -> "Weight";
            case "dateOfBirth" -> "Date of birth";
            case "owner" -> "Owner name";
            case "ownerId" -> "Owner";
            case "address" -> "Address";
            case "federation" -> "Federation";
            case "photo" -> "Photo";
            case "lastVaccinationDate" -> "Last vaccination date";
            case "lastVaccinationPlace" -> "Last vaccination place";
            case "lastVaccinationVet" -> "Last vaccination vet";
            case "allergies" -> "Allergies";
            case "chronicConditions" -> "Chronic conditions";
            case "knownMedications" -> "Long-term medications";
            case "assignedVeterinarianId" -> "Assigned veterinarian";
            case "recordStatus" -> "Record status";
            default -> field;
        };
    }

    private static String normalizePhoto(String photo) {
        if (photo == null || photo.isBlank()) {
            return "";
        }
        // Avoid storing huge base64 blobs in history
        return "present:" + Integer.toHexString(photo.hashCode());
    }

    private static String displayValue(String field, String value) {
        if ("photo".equals(field)) {
            if (value == null || value.isBlank()) {
                return "(none)";
            }
            return "(updated)";
        }
        return blankAsEmpty(value);
    }

    private static String str(Object value) {
        return value == null ? "" : String.valueOf(value);
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }

    private static String blankAsEmpty(String value) {
        if (value == null || value.isBlank()) {
            return "";
        }
        return value;
    }
}
