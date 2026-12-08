package com.bayport.service;

/**
 * Decides whether a reminder can go out by email, SMS, or not at all.
 */
public final class ReminderDispatchPolicy {

    public enum Channel {
        BOTH,
        EMAIL,
        SMS;

        public static Channel from(String raw) {
            if (raw == null || raw.isBlank()) {
                return BOTH;
            }
            String value = raw.trim().toUpperCase(java.util.Locale.ROOT);
            return switch (value) {
                case "EMAIL", "EMAIL_ONLY", "MAIL" -> EMAIL;
                case "SMS", "SMS_ONLY", "TEXT" -> SMS;
                case "BOTH", "ALL", "EMAIL_SMS", "EMAIL+SMS" -> BOTH;
                default -> BOTH;
            };
        }
    }

    public record Plan(boolean hasContact, boolean sendEmail, boolean sendSms) {}

    private ReminderDispatchPolicy() {}

    public static Plan plan(String email, String phone, boolean mailConfigured, boolean smsConfigured) {
        return plan(email, phone, mailConfigured, smsConfigured, Channel.BOTH);
    }

    public static Plan plan(
            String email,
            String phone,
            boolean mailConfigured,
            boolean smsConfigured,
            Channel channel) {
        Channel preferred = channel == null ? Channel.BOTH : channel;
        boolean hasEmail = email != null && !email.isBlank();
        boolean hasPhone = phone != null && !phone.isBlank();
        boolean wantEmail = preferred == Channel.BOTH || preferred == Channel.EMAIL;
        boolean wantSms = preferred == Channel.BOTH || preferred == Channel.SMS;
        boolean sendEmail = wantEmail && hasEmail && mailConfigured;
        boolean sendSms = wantSms && hasPhone && smsConfigured;
        boolean hasContact = (wantEmail && hasEmail) || (wantSms && hasPhone);
        return new Plan(hasContact, sendEmail, sendSms);
    }

    public static boolean allowForPet(String recordStatus) {
        if (recordStatus == null || recordStatus.isBlank()) {
            return true;
        }
        String status = recordStatus.trim().toUpperCase(java.util.Locale.ROOT);
        return !"DECEASED".equals(status) && !"INACTIVE".equals(status);
    }

    public static boolean allowForOwner(boolean optedOut) {
        return !optedOut;
    }
}
