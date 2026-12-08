package com.bayport.dto;

import com.bayport.entity.Reminder;

public class ReminderDTO {

    private Long id;
    private Long petId;
    private Long ownerId;
    private Long consultationId;
    private String petCode;
    private String petName;
    private String ownerName;
    private String ownerEmail;
    private String ownerPhone;
    private String date;
    private String serviceDate;
    /** Optional create/update hint: notificationDate = serviceDate - advanceDays. */
    private Integer advanceDays;
    private String message;
    private String title;
    private boolean sent;
    private boolean failed;
    private String lastError;
    private String status;
    private String sentAt;
    private String type;
    private String targetEmail;

    public Long getId() {
        return id;
    }
    public void setId(Long id) {
        this.id = id;
    }

    public Long getPetId() {
        return petId;
    }
    public void setPetId(Long petId) {
        this.petId = petId;
    }

    public Long getOwnerId() {
        return ownerId;
    }
    public void setOwnerId(Long ownerId) {
        this.ownerId = ownerId;
    }

    public Long getConsultationId() {
        return consultationId;
    }
    public void setConsultationId(Long consultationId) {
        this.consultationId = consultationId;
    }

    public String getPetCode() {
        return petCode;
    }
    public void setPetCode(String petCode) {
        this.petCode = petCode;
    }

    public String getPetName() {
        return petName;
    }
    public void setPetName(String petName) {
        this.petName = petName;
    }

    public String getOwnerName() {
        return ownerName;
    }
    public void setOwnerName(String ownerName) {
        this.ownerName = ownerName;
    }

    public String getDate() {
        return date;
    }
    public void setDate(String date) {
        this.date = date;
    }

    public String getServiceDate() {
        return serviceDate;
    }
    public void setServiceDate(String serviceDate) {
        this.serviceDate = serviceDate;
    }

    public Integer getAdvanceDays() {
        return advanceDays;
    }
    public void setAdvanceDays(Integer advanceDays) {
        this.advanceDays = advanceDays;
    }

    public String getMessage() {
        return message;
    }
    public void setMessage(String message) {
        this.message = message;
    }

    public String getTitle() {
        return title;
    }
    public void setTitle(String title) {
        this.title = title;
    }

    public boolean isSent() {
        return sent;
    }
    public void setSent(boolean sent) {
        this.sent = sent;
    }

    public boolean isFailed() {
        return failed;
    }
    public void setFailed(boolean failed) {
        this.failed = failed;
    }

    public String getLastError() {
        return lastError;
    }
    public void setLastError(String lastError) {
        this.lastError = lastError;
    }

    public String getStatus() {
        return status;
    }
    public void setStatus(String status) {
        this.status = status;
    }

    public String getType() { return type; }
    public void setType(String type) { this.type = type; }

    public String getOwnerEmail() { return ownerEmail; }
    public void setOwnerEmail(String ownerEmail) { this.ownerEmail = ownerEmail; }

    public String getOwnerPhone() { return ownerPhone; }
    public void setOwnerPhone(String ownerPhone) { this.ownerPhone = ownerPhone; }

    public String getSentAt() { return sentAt; }
    public void setSentAt(String sentAt) { this.sentAt = sentAt; }

    public String getTargetEmail() { return targetEmail; }
    public void setTargetEmail(String targetEmail) { this.targetEmail = targetEmail; }

    public static ReminderDTO from(Reminder r, String petName, String ownerName, String ownerEmail) {
        return from(r, null, petName, ownerName, ownerEmail, null);
    }

    public static ReminderDTO from(Reminder r, String petCode, String petName, String ownerName, String ownerEmail) {
        return from(r, petCode, petName, ownerName, ownerEmail, null);
    }

    public static ReminderDTO from(Reminder r, String petCode, String petName, String ownerName,
                                   String ownerEmail, String ownerPhone) {
        ReminderDTO dto = new ReminderDTO();
        dto.setId(r.getId());
        dto.setPetId(r.getPetId());
        dto.setOwnerId(r.getOwnerId());
        dto.setConsultationId(r.getConsultationId());
        dto.setDate(r.getDate() != null ? r.getDate().toString() : null);
        dto.setServiceDate(r.getServiceDate() != null ? r.getServiceDate().toString() : null);
        dto.setMessage(r.getMessage());
        dto.setTitle(r.getTitle());
        dto.setSent(r.isSent());
        dto.setFailed(r.isFailed());
        dto.setLastError(r.getLastError());
        dto.setStatus(resolveStatus(r));
        dto.setPetCode(petCode);
        dto.setPetName(petName);
        dto.setOwnerName(ownerName);
        dto.setOwnerEmail(ownerEmail);
        dto.setOwnerPhone(ownerPhone);
        dto.setType(r.getType() != null ? r.getType().name() : null);
        dto.setSentAt(r.getSentAt() != null ? r.getSentAt().toString() : null);
        dto.setTargetEmail(r.getTargetEmail());
        return dto;
    }

    public static String resolveStatus(Reminder r) {
        if (r == null) {
            return "Pending";
        }
        if (r.isSent()) {
            return "Sent";
        }
        if (r.isFailed()) {
            return "Failed";
        }
        return "Pending";
    }
}
