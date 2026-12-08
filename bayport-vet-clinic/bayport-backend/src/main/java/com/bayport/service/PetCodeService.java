package com.bayport.service;

import com.bayport.entity.Pet;
import com.bayport.entity.PetCodeSequence;
import com.bayport.repository.PetCodeSequenceRepository;
import com.bayport.repository.PetRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Allocates permanent Unique Pet IDs in the form {@code BVC-PET-000001}.
 * IDs are never reused and are never derived from editable pet attributes.
 */
@Service
public class PetCodeService {

    public static final String PREFIX = "BVC-PET-";
    private static final Pattern CODE_PATTERN =
            Pattern.compile("^BVC-PET-(\\d{6})$", Pattern.CASE_INSENSITIVE);
    private static final Logger log = LoggerFactory.getLogger(PetCodeService.class);

    private final PetCodeSequenceRepository sequenceRepository;
    private final PetRepository petRepository;

    public PetCodeService(PetCodeSequenceRepository sequenceRepository, PetRepository petRepository) {
        this.sequenceRepository = sequenceRepository;
        this.petRepository = petRepository;
    }

    public static String format(long sequenceNumber) {
        if (sequenceNumber < 1) {
            throw new IllegalArgumentException("Pet code sequence must be >= 1");
        }
        if (sequenceNumber > 999999L) {
            throw new IllegalStateException("Pet code sequence exhausted (max 999999)");
        }
        return String.format(Locale.ROOT, "BVC-PET-%06d", sequenceNumber);
    }

    public static boolean isValid(String code) {
        return code != null && CODE_PATTERN.matcher(code.trim()).matches();
    }

    /** Normalize user input for search (accepts BVC-PET-1, bvc-pet-000001, etc.). */
    public static String normalizeForSearch(String raw) {
        if (raw == null) {
            return null;
        }
        String trimmed = raw.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        Matcher m = CODE_PATTERN.matcher(trimmed.toUpperCase(Locale.ROOT));
        if (m.matches()) {
            return format(Long.parseLong(m.group(1)));
        }
        String upper = trimmed.toUpperCase(Locale.ROOT);
        if (upper.startsWith("BVC-PET-")) {
            String num = upper.substring("BVC-PET-".length()).replaceAll("\\D", "");
            if (!num.isEmpty()) {
                try {
                    return format(Long.parseLong(num));
                } catch (Exception ignored) {
                    return upper;
                }
            }
        }
        if (trimmed.matches("\\d{1,6}")) {
            try {
                return format(Long.parseLong(trimmed));
            } catch (Exception ignored) {
                return trimmed;
            }
        }
        return trimmed;
    }

    @Transactional
    public String allocateNext() {
        PetCodeSequence seq = sequenceRepository.findForUpdate().orElseGet(this::bootstrapSequenceLocked);
        long value = seq.getNextValue();
        if (value < 1) {
            value = 1;
        }
        seq.setNextValue(value + 1);
        sequenceRepository.saveAndFlush(seq);
        return format(value);
    }

    /**
     * Assigns codes to every pet missing {@code pet_code}, ordered by internal id,
     * then advances the sequence past the highest assigned number.
     */
    @Transactional
    public int backfillMissingCodes() {
        ensureSequenceRow();
        List<Pet> missing = petRepository.findByPetCodeIsNullOrderByIdAsc();
        if (missing.isEmpty()) {
            syncSequenceToMaxAssigned();
            return 0;
        }

        int assigned = 0;
        for (Pet pet : missing) {
            pet.setPetCode(allocateNext());
            petRepository.save(pet);
            assigned++;
        }
        petRepository.flush();
        log.info("Assigned Unique Pet IDs to {} existing pet(s)", assigned);
        return assigned;
    }

    @Transactional
    public void syncSequenceToMaxAssigned() {
        PetCodeSequence seq = sequenceRepository.findForUpdate().orElseGet(this::bootstrapSequenceLocked);
        long maxAssigned = petRepository.findAll().stream()
                .map(Pet::getPetCode)
                .filter(PetCodeService::isValid)
                .map(code -> {
                    Matcher m = CODE_PATTERN.matcher(code.trim().toUpperCase(Locale.ROOT));
                    return m.matches() ? Long.parseLong(m.group(1)) : 0L;
                })
                .max(Comparator.naturalOrder())
                .orElse(0L);
        long desiredNext = Math.max(seq.getNextValue(), maxAssigned + 1);
        if (desiredNext != seq.getNextValue()) {
            seq.setNextValue(desiredNext);
            sequenceRepository.saveAndFlush(seq);
        }
    }

    private void ensureSequenceRow() {
        if (sequenceRepository.findById(1).isEmpty()) {
            PetCodeSequence created = new PetCodeSequence();
            created.setId(1);
            created.setNextValue(1L);
            sequenceRepository.saveAndFlush(created);
        }
    }

    private PetCodeSequence bootstrapSequenceLocked() {
        ensureSequenceRow();
        return sequenceRepository.findForUpdate()
                .orElseThrow(() -> new IllegalStateException("Unable to initialize pet_code_sequence"));
    }
}
