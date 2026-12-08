package com.bayport.web;

import com.bayport.entity.Reminder;
import com.bayport.entity.Owner;
import com.bayport.entity.Pet;
import com.bayport.repository.ReminderRepository;
import com.bayport.repository.OwnerRepository;
import com.bayport.repository.PetRepository;
import com.bayport.service.EmailTemplateService;
import com.bayport.service.EmailService;
import com.bayport.service.ReminderDispatchPolicy;
import com.bayport.service.SmsService;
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
    private final SmsService smsService;
    private final EmailTemplateService templateService;

    public ReminderEmailController(
            ReminderRepository reminders,
            OwnerRepository owners,
            PetRepository pets,
            EmailService emailService,
            SmsService smsService,
            EmailTemplateService templateService
    ) {
        this.reminders = reminders;
        this.owners = owners;
        this.pets = pets;
        this.emailService = emailService;
        this.smsService = smsService;
        this.templateService = templateService;
    }

    @PostMapping("/{id}")
    public Map<String, Object> sendEmailForReminder(
            @PathVariable Long id,
            @RequestBody Map<String, String> request
    ) {
        Reminder r = reminders.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Reminder not found"));

        boolean allowResend = Boolean.parseBoolean(
                request != null ? request.getOrDefault("allowResend", "false") : "false");
        if (r.isSent() && !allowResend) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "This reminder was already sent successfully. Use Resend if you need to send it again.");
        }

        boolean mailReady = emailService.isConfigured();
        boolean smsReady = smsService.isConfigured();
        ReminderDispatchPolicy.Channel channel = ReminderDispatchPolicy.Channel.from(
                request != null ? request.get("channels") : null);
        if ((channel == ReminderDispatchPolicy.Channel.EMAIL && !mailReady)
                || (channel == ReminderDispatchPolicy.Channel.SMS && !smsReady)
                || (channel == ReminderDispatchPolicy.Channel.BOTH && !mailReady && !smsReady)) {
            if (!r.isSent()) {
                r.markFailed("Selected delivery channel is not configured");
                reminders.save(r);
            }
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    channel == ReminderDispatchPolicy.Channel.EMAIL
                            ? "Email is not configured. Set mail credentials, then restart."
                            : (channel == ReminderDispatchPolicy.Channel.SMS
                            ? "SMS is not configured. Enable Semaphore in data/sms.env, then restart."
                            : "Neither email nor SMS is configured. Set mail credentials and/or Semaphore, then restart."));
        }

        Pet pet = r.getPetId() != null ? pets.findById(r.getPetId()).orElse(null) : null;
        Owner owner = resolveOwner(r, pet);

        String template = request.get("template");
        String subject = request.getOrDefault("subject", "Bayport Reminder");

        int emailed = 0;
        int texted = 0;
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
                if (r.getTitle() != null && !r.getTitle().isBlank()
                        && (subject == null || subject.isBlank() || "Bayport Reminder".equals(subject))) {
                    baseSubject = r.getTitle();
                }
                final String subjectTemplate = baseSubject;

                for (Owner o : owners.findAll()) {
                    if (!ReminderDispatchPolicy.allowForOwner(o.isReminderOptOut())) {
                        continue;
                    }
                    String personalizedBody = bodyTemplate.replace(
                            "{{ownerName}}", o.getFullName() == null ? "Pet Owner" : o.getFullName());
                    String personalizedSubject = subjectTemplate.replace(
                            "{{ownerName}}", o.getFullName() == null ? "Pet Owner" : o.getFullName());
                    ReminderDispatchPolicy.Plan plan = ReminderDispatchPolicy.plan(
                            o.getEmail(), o.getPhone(), mailReady, smsReady, channel);
                    if (!plan.hasContact()) {
                        continue;
                    }
                    if (plan.sendEmail()) {
                        emailService.send(o.getEmail().trim(), personalizedSubject, personalizedBody);
                        emailed++;
                    }
                    if (plan.sendSms()) {
                        SmsService.SmsResult sms = smsService.sendAnnouncement(o.getPhone(), personalizedBody);
                        if (sms.accepted()) {
                            texted++;
                        }
                    }
                }
                if (emailed == 0 && texted == 0) {
                    throw new IllegalArgumentException(channelFailureMessage(channel));
                }
                r.markSent();
                r.setTargetEmail(null);
                reminders.save(r);
            } else {
                if (pet != null && !ReminderDispatchPolicy.allowForPet(pet.getRecordStatus())) {
                    throw new IllegalArgumentException("This pet is inactive or deceased — reminder was not sent.");
                }
                if (owner != null && !ReminderDispatchPolicy.allowForOwner(owner.isReminderOptOut())) {
                    throw new IllegalArgumentException("This owner opted out of reminders.");
                }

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
                if (body == null || body.isBlank()) {
                    body = "This is a reminder from Bayport Veterinary Clinic regarding your pet.";
                }

                String finalSubject = subject;
                for (String key : values.keySet()) {
                    finalSubject = finalSubject.replace("{{" + key + "}}", values.get(key) == null ? "" : values.get(key));
                }

                String destination = request.getOrDefault(
                        "to",
                        owner != null ? owner.getEmail() : r.getTargetEmail()
                );
                String phone = owner != null ? owner.getPhone() : null;
                ReminderDispatchPolicy.Plan plan = ReminderDispatchPolicy.plan(
                        destination, phone, mailReady, smsReady, channel);

                if (!plan.hasContact()) {
                    throw new IllegalArgumentException(channelFailureMessage(channel));
                }
                if (!plan.sendEmail() && !plan.sendSms()) {
                    throw new IllegalArgumentException(
                            "Contact exists but the selected channel is not configured or missing contact details");
                }

                if (plan.sendEmail()) {
                    if (destination == null || destination.isBlank()) {
                        throw new IllegalArgumentException("Recipient email is required for email delivery.");
                    }
                    emailService.send(destination.trim(), finalSubject, body);
                    emailed = 1;
                    r.setTargetEmail(destination.trim());
                }
                if (plan.sendSms()) {
                    SmsService.SmsResult sms = smsService.sendAnnouncement(phone, body);
                    if (!sms.accepted() && emailed == 0) {
                        throw new IllegalStateException(
                                sms.detail() == null ? "SMS was not accepted by Semaphore" : sms.detail());
                    }
                    if (sms.accepted()) {
                        texted = 1;
                    }
                }
                if (emailed == 0 && texted == 0) {
                    throw new IllegalStateException("No successful delivery for the selected channel.");
                }
                r.markSent();
                reminders.save(r);
            }
        } catch (ResponseStatusException ex) {
            throw ex;
        } catch (Exception e) {
            String detail = emailService.toClientMessage(e);
            // Keep historical Sent status if this was an explicit resend that failed.
            if (!r.isSent()) {
                r.markFailed(detail);
                reminders.save(r);
            }
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, detail, e);
        }

        Map<String, Object> response = new HashMap<>();
        response.put("status", "sent");
        response.put("reminderId", r.getId());
        response.put("emailSent", emailed);
        response.put("smsSent", texted);
        response.put("channels", channel.name());
        response.put("sentAt", r.getSentAt() != null ? r.getSentAt().toString() : null);
        return response;
    }

    private static String channelFailureMessage(ReminderDispatchPolicy.Channel channel) {
        return switch (channel) {
            case EMAIL -> "No pet owners with an email address on file for email delivery";
            case SMS -> "No pet owners with a mobile number on file for SMS delivery";
            case BOTH -> "No pet owners with an email or mobile number on file (or channels not configured)";
        };
    }

    /** Prefer reminder.ownerId; fall back to the pet's linked owner (phone lives on Owner). */
    private Owner resolveOwner(Reminder reminder, Pet pet) {
        if (reminder.getOwnerId() != null) {
            Owner byReminder = owners.findById(reminder.getOwnerId()).orElse(null);
            if (byReminder != null) {
                return byReminder;
            }
        }
        if (pet != null && pet.getOwnerId() != null) {
            return owners.findById(pet.getOwnerId()).orElse(null);
        }
        return null;
    }
}
