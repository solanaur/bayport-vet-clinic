package com.bayport.web;

import com.bayport.entity.Reminder;
import com.bayport.entity.Owner;
import com.bayport.entity.Pet;
import com.bayport.repository.ReminderRepository;
import com.bayport.repository.OwnerRepository;
import com.bayport.repository.PetRepository;
import com.bayport.service.EmailTemplateService;
import com.bayport.service.EmailService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.HashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/reminder-email")
public class ReminderEmailController {

    private final ReminderRepository reminders;
    private final OwnerRepository owners;
    private final PetRepository pets;
    private final EmailService emailService;
    private final EmailTemplateService templateService;

    public ReminderEmailController(
            ReminderRepository reminders,
            OwnerRepository owners,
            PetRepository pets,
            EmailService emailService,
            EmailTemplateService templateService
    ) {
        this.reminders = reminders;
        this.owners = owners;
        this.pets = pets;
        this.emailService = emailService;
        this.templateService = templateService;
    }

    @PostMapping("/{id}")
    public Map<String, Object> sendEmailForReminder(
            @PathVariable Long id,
            @RequestBody Map<String, String> request
    ) {
        Reminder r = reminders.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Reminder not found"));

        if (!emailService.isConfigured()) {
            r.markFailed("Email is not configured");
            reminders.save(r);
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Email is not configured. On the desktop app, set SPRING_MAIL_USERNAME and SPRING_MAIL_PASSWORD (Gmail App Password) in data/mail.env and restart. For cloud, set SMTP, Resend, or Brevo keys.");
        }

        Owner owner = r.getOwnerId() != null ? owners.findById(r.getOwnerId()).orElse(null) : null;
        Pet pet = r.getPetId() != null ? pets.findById(r.getPetId()).orElse(null) : null;

        String template = request.get("template");
        String subject = request.getOrDefault("subject", "Bayport Reminder");

        try {
            if (r.getType() == com.bayport.entity.ReminderType.GENERAL && r.getOwnerId() == null) {
                String baseBody = r.getMessage();
                if (template != null && !template.isBlank()) {
                    Map<String, String> generalValues = new HashMap<>();
                    String contentDate = r.contentDate() != null ? r.contentDate().toString() : "";
                    generalValues.put("date", contentDate);
                    baseBody = templateService.applyTemplate(template, generalValues);
                }
                final String bodyTemplate = baseBody;

                String baseSubject = subject;
                if (r.contentDate() != null) {
                    baseSubject = baseSubject.replace("{{date}}", r.contentDate().toString());
                }
                if (r.getTitle() != null && !r.getTitle().isBlank() && (subject == null || subject.isBlank() || "Bayport Reminder".equals(subject))) {
                    baseSubject = r.getTitle();
                }
                final String subjectTemplate = baseSubject;

                int sentTo = 0;
                for (Owner o : owners.findAll()) {
                    if (o.getEmail() == null || o.getEmail().trim().isEmpty()) {
                        continue;
                    }
                    String personalizedBody = bodyTemplate.replace("{{ownerName}}", o.getFullName() == null ? "Pet Owner" : o.getFullName());
                    String personalizedSubject = subjectTemplate.replace("{{ownerName}}", o.getFullName() == null ? "Pet Owner" : o.getFullName());
                    emailService.send(o.getEmail(), personalizedSubject, personalizedBody);
                    sentTo++;
                }
                if (sentTo == 0) {
                    throw new IllegalArgumentException("No pet owners with an email address on file");
                }
                r.markSent();
                r.setTargetEmail(null);
                reminders.save(r);
            } else {
                String contentDate = r.contentDate() != null ? r.contentDate().toString() : "";
                Map<String, String> values = new HashMap<>();
                values.put("petName", pet != null ? pet.getName() : "");
                values.put("ownerName", owner != null ? owner.getFullName() : "");
                values.put("date", contentDate);
                values.put("message", r.getMessage());
                values.put("followUpDate", contentDate);
                values.put("dateStart", contentDate);
                values.put("dateEnd", contentDate);

                String body = template != null && !template.isBlank()
                        ? templateService.applyTemplate(template, values)
                        : r.getMessage();

                String finalSubject = subject;
                for (String key : values.keySet()) {
                    finalSubject = finalSubject.replace("{{" + key + "}}", values.get(key) == null ? "" : values.get(key));
                }

                String destination = request.getOrDefault(
                        "to",
                        owner != null ? owner.getEmail() : r.getTargetEmail()
                );
                if (destination == null || destination.isBlank()) {
                    throw new IllegalArgumentException("No recipient email specified for reminder");
                }
                emailService.send(destination, finalSubject, body);
                r.markSent();
                r.setTargetEmail(destination);
                reminders.save(r);
            }
        } catch (ResponseStatusException ex) {
            throw ex;
        } catch (Exception e) {
            String detail = emailService.toClientMessage(e);
            r.markFailed(detail);
            reminders.save(r);
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, detail, e);
        }

        Map<String, Object> response = new HashMap<>();
        response.put("status", "sent");
        response.put("reminderId", r.getId());
        response.put("sentAt", r.getSentAt() != null ? r.getSentAt().toString() : null);
        return response;
    }
}
