package com.bayport.service;

import com.bayport.entity.AuditLog;
import com.bayport.entity.Owner;
import com.bayport.entity.User;
import com.bayport.repository.AuditLogRepository;
import com.bayport.repository.OwnerRepository;
import com.bayport.repository.UserRepository;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@Service
public class SmsAdminService {

    private static final DateTimeFormatter DISPLAY_TIME =
            DateTimeFormatter.ofPattern("MMM d, yyyy h:mm a").withLocale(Locale.US);
    private static final Set<String> SMS_ACTIONS = Set.of(
            "SMS_ANNOUNCEMENT",
            "SMS_PAUSED",
            "SMS_RESUMED",
            "MFA_REQUIRED",
            "OTP_RESENT",
            "OTP_SEND_FAILED",
            "OTP_VERIFIED",
            "OTP_FAILED"
    );

    private final SmsService smsService;
    private final OwnerRepository ownerRepository;
    private final UserRepository userRepository;
    private final AuditLogRepository auditLogRepository;

    public SmsAdminService(
            SmsService smsService,
            OwnerRepository ownerRepository,
            UserRepository userRepository,
            AuditLogRepository auditLogRepository) {
        this.smsService = smsService;
        this.ownerRepository = ownerRepository;
        this.userRepository = userRepository;
        this.auditLogRepository = auditLogRepository;
    }

    public Map<String, Object> snapshot() {
        Map<String, Object> body = new LinkedHashMap<>();
        boolean envConfigured = smsService.isEnvConfigured();
        boolean outboundEnabled = smsService.isOutboundEnabled();
        boolean live = smsService.isConfigured();

        body.put("provider", smsService.describeProvider());
        body.put("sender", smsService.getSender());
        body.put("envEnabled", smsService.isEnvFlagOn());
        body.put("envConfigured", envConfigured);
        body.put("outboundEnabled", outboundEnabled);
        body.put("live", live);
        body.put("statusLabel", statusLabel(envConfigured, outboundEnabled));
        body.put("acceptedSinceStart", smsService.acceptedSinceStart());
        body.put("failedSinceStart", smsService.failedSinceStart());
        body.put("processStartedAt", smsService.startedAt().toString());

        long ownersWithPhone = ownerRepository.findAll().stream()
                .map(Owner::getPhone)
                .filter(phone -> phone != null && !phone.isBlank())
                .count();
        long staffWithPhone = userRepository.findAll().stream()
                .map(User::getPhone)
                .filter(phone -> phone != null && !phone.isBlank())
                .count();
        body.put("ownersWithPhone", ownersWithPhone);
        body.put("staffWithPhone", staffWithPhone);

        Map<String, Object> account = smsService.providerAccount();
        body.put("account", account);
        body.put("recentMessages", smsService.recentProviderMessages(25));
        body.put("recentActivity", recentClinicActivity(40));
        body.put("uses", List.of(
                "Pet / owner reminders (when SMS is selected on send)",
                "Clinic SMS announcement from Reminders",
                "Login OTP uses email only — not SMS"
        ));
        return body;
    }

    public Map<String, Object> setOutboundEnabled(boolean enabled) {
        smsService.setOutboundEnabled(enabled);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("outboundEnabled", smsService.isOutboundEnabled());
        body.put("envConfigured", smsService.isEnvConfigured());
        body.put("live", smsService.isConfigured());
        body.put("statusLabel", statusLabel(smsService.isEnvConfigured(), smsService.isOutboundEnabled()));
        return body;
    }

    private List<Map<String, Object>> recentClinicActivity(int limit) {
        List<Map<String, Object>> rows = new ArrayList<>();
        for (AuditLog log : auditLogRepository.findAll(Sort.by(Sort.Direction.DESC, "timestamp"))) {
            String action = log.getAction() == null ? "" : log.getAction().trim().toUpperCase(Locale.ROOT);
            if (!SMS_ACTIONS.contains(action) && !action.contains("SMS") && !action.contains("OTP")) {
                continue;
            }
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("action", log.getAction());
            row.put("entity", log.getEntityName());
            row.put("details", log.getDetails());
            row.put("username", log.getUsername());
            if (log.getTimestamp() != null) {
                row.put("timestamp", log.getTimestamp().toString());
                row.put("timestampDisplay", DISPLAY_TIME.format(log.getTimestamp().atZone(ZoneId.systemDefault())));
            }
            rows.add(row);
            if (rows.size() >= limit) {
                break;
            }
        }
        return rows;
    }

    private static String statusLabel(boolean envConfigured, boolean outboundEnabled) {
        if (!envConfigured) {
            return "Not configured";
        }
        if (!outboundEnabled) {
            return "Paused";
        }
        return "Live";
    }
}
