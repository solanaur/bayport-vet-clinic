package com.bayport.web;

import com.bayport.dto.ReminderDTO;
import com.bayport.entity.Owner;
import com.bayport.entity.Pet;
import com.bayport.entity.Reminder;
import com.bayport.entity.ReminderType;
import com.bayport.repository.OwnerRepository;
import com.bayport.repository.PetRepository;
import com.bayport.repository.ReminderRepository;
import com.bayport.service.ReminderDispatchPolicy;
import com.bayport.service.ReminderScheduler;
import com.bayport.util.ClinicTime;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/reminders")
public class ReminderController {

    private final ReminderRepository repo;
    private final PetRepository pets;
    private final OwnerRepository owners;
    private final ReminderScheduler reminderScheduler;

    public ReminderController(
            ReminderRepository repo,
            PetRepository pets,
            OwnerRepository owners,
            ReminderScheduler reminderScheduler) {
        this.repo = repo;
        this.pets = pets;
        this.owners = owners;
        this.reminderScheduler = reminderScheduler;
    }

    private ReminderDTO map(Reminder r) {
        Pet pet = r.getPetId() != null ? pets.findById(r.getPetId()).orElse(null) : null;
        Owner owner = r.getOwnerId() != null ? owners.findById(r.getOwnerId()).orElse(null) : null;

        if (owner == null && pet != null && pet.getOwnerId() != null) {
            owner = owners.findById(pet.getOwnerId()).orElse(null);
        }

        String petCode = pet != null && pet.getPetCode() != null && !pet.getPetCode().isBlank()
                ? pet.getPetCode().trim()
                : null;
        String petName = pet != null && pet.getName() != null && !pet.getName().isBlank()
                ? pet.getName().trim()
                : null;
        String ownerName = owner != null && owner.getFullName() != null && !owner.getFullName().isBlank()
                ? owner.getFullName().trim()
                : null;
        if (ownerName == null && pet != null && pet.getOwner() != null && !pet.getOwner().isBlank()) {
            ownerName = pet.getOwner().trim();
        }

        String ownerEmail = owner != null ? owner.getEmail() : null;
        String ownerPhone = owner != null ? owner.getPhone() : null;
        return ReminderDTO.from(r, petCode, petName, ownerName, ownerEmail, ownerPhone);
    }

    @GetMapping
    public List<ReminderDTO> all() {
        return repo.findAll()
                .stream()
                .map(this::map)
                .collect(Collectors.toList());
    }

    @GetMapping("/pet/{petId}")
    public List<ReminderDTO> getPetReminders(@PathVariable Long petId) {
        return repo.findByPetId(petId)
                .stream()
                .map(this::map)
                .collect(Collectors.toList());
    }

    @PostMapping
    public ReminderDTO create(@RequestBody ReminderDTO body) {
        Reminder r = new Reminder();
        applyPayload(r, body, true);
        r.markPending();
        return map(repo.save(r));
    }

    @PutMapping("/{id}")
    public ReminderDTO update(@PathVariable Long id, @RequestBody ReminderDTO body) {
        Reminder existing = repo.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Reminder not found"));
        if (existing.isSent()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Sent reminders are historical and cannot be edited");
        }
        applyPayload(existing, body, false);
        existing.markPending();
        return map(repo.save(existing));
    }

    private void applyPayload(Reminder target, ReminderDTO body, boolean creating) {
        if (body == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Reminder payload is required");
        }
        if (body.getMessage() == null || body.getMessage().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Message is required");
        }

        ReminderType type = parseType(body.getType(), body.getPetId(), creating ? null : target.getType());
        target.setType(type);
        target.setMessage(body.getMessage().trim());
        target.setTargetEmail(blankToNull(body.getTargetEmail()));

        LocalDate contentDate = parseOptionalDate(body.getServiceDate(), "Event / service date");
        // Prefer server-side calculation: notification = service/event − advanceDays.
        LocalDate notificationDate = resolveNotificationDate(body, contentDate);

        if (type == ReminderType.PET) {
            Long petId = body.getPetId() != null ? body.getPetId() : target.getPetId();
            if (petId == null) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "petId is required for Pet reminders");
            }
            Pet pet = pets.findById(petId)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Pet not found for reminder"));
            if (contentDate == null) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Scheduled check-up / service date is required");
            }
            validatePetDates(notificationDate, contentDate);
            target.setPetId(petId);
            target.setOwnerId(pet.getOwnerId());
            target.setDate(notificationDate);
            target.setServiceDate(contentDate);
            // Persist template-derived title so list/view/send stay consistent.
            String petTitle = body.getTitle() != null ? body.getTitle().trim() : target.getTitle();
            target.setTitle(petTitle != null && !petTitle.isBlank() ? petTitle : null);
        } else {
            validateGeneralDates(notificationDate, contentDate);
            if (notificationDate.isBefore(ClinicTime.today())) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Notification date cannot be in the past");
            }
            String title = body.getTitle() != null ? body.getTitle().trim() : target.getTitle();
            if (title == null || title.isBlank()) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Title is required for general reminders");
            }
            target.setPetId(null);
            target.setOwnerId(body.getOwnerId());
            target.setDate(notificationDate);
            target.setServiceDate(contentDate);
            target.setTitle(title);
        }
    }

    /**
     * When advanceDays is provided with a service/event date, always derive the notification date
     * server-side so a stale or incorrect client date cannot overwrite the schedule.
     */
    private static LocalDate resolveNotificationDate(ReminderDTO body, LocalDate contentDate) {
        Integer advanceDays = body.getAdvanceDays();
        if (advanceDays != null && contentDate != null) {
            if (advanceDays < 0 || advanceDays > 365) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Advance notification days must be between 0 and 365");
            }
            return contentDate.minusDays(advanceDays.longValue());
        }
        return parseDate(body.getDate(), "Notification date");
    }

    private static ReminderType parseType(String raw, Long petId, ReminderType fallback) {
        if (raw != null && !raw.isBlank()) {
            try {
                return ReminderType.valueOf(raw.trim().toUpperCase());
            } catch (IllegalArgumentException ex) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid reminder type");
            }
        }
        if (fallback != null) {
            return fallback;
        }
        return petId != null ? ReminderType.PET : ReminderType.GENERAL;
    }

    private static LocalDate parseDate(String raw, String label) {
        if (raw == null || raw.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, label + " is required");
        }
        try {
            return LocalDate.parse(raw.trim().substring(0, Math.min(10, raw.trim().length())));
        } catch (DateTimeParseException | IndexOutOfBoundsException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, label + " must be a valid YYYY-MM-DD date");
        }
    }

    private static LocalDate parseOptionalDate(String raw, String label) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return LocalDate.parse(raw.trim().substring(0, Math.min(10, raw.trim().length())));
        } catch (DateTimeParseException | IndexOutOfBoundsException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, label + " must be a valid YYYY-MM-DD date");
        }
    }

    private static String blankToNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }

    private static void validatePetDates(LocalDate sendDate, LocalDate serviceDate) {
        if (serviceDate == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Scheduled check-up / service date is required");
        }
        if (sendDate == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Notification date is required");
        }
        if (sendDate.isBefore(ClinicTime.today())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Notification date cannot be in the past");
        }
        if (sendDate.isAfter(serviceDate)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Notification date cannot be later than the scheduled check-up / service date");
        }
    }

    private static void validateGeneralDates(LocalDate notificationDate, LocalDate eventDate) {
        if (notificationDate == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Notification date is required");
        }
        if (eventDate != null && notificationDate.isAfter(eventDate)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Notification date cannot be later than the event / effective date");
        }
    }

    @DeleteMapping("/{id}")
    public void delete(@PathVariable Long id) {
        repo.deleteById(id);
    }

    /** Manually trigger delivery of all due pet reminders (same logic as the hourly scheduler). */
    @PostMapping("/dispatch-due")
    public Map<String, Object> dispatchDue(@RequestBody(required = false) Map<String, String> body) {
        ReminderDispatchPolicy.Channel channel = ReminderDispatchPolicy.Channel.from(
                body != null ? body.get("channels") : null);
        return reminderScheduler.sendDueReminders(channel);
    }
}
