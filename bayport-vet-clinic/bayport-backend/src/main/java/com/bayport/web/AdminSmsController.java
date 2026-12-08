package com.bayport.web;

import com.bayport.service.AuditLogService;
import com.bayport.service.SmsAdminService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/admin/sms")
@PreAuthorize("hasRole('ADMIN')")
public class AdminSmsController {

    private final SmsAdminService smsAdminService;
    private final AuditLogService auditLogService;

    public AdminSmsController(SmsAdminService smsAdminService, AuditLogService auditLogService) {
        this.smsAdminService = smsAdminService;
        this.auditLogService = auditLogService;
    }

    @GetMapping
    public Map<String, Object> status() {
        return smsAdminService.snapshot();
    }

    @PostMapping("/outbound")
    public ResponseEntity<?> setOutbound(@RequestBody Map<String, Object> body, HttpServletRequest request) {
        Object raw = body == null ? null : body.get("enabled");
        if (raw == null) {
            return ResponseEntity.badRequest().body(Map.of("error", "Pass enabled: true or false."));
        }
        boolean enabled = raw instanceof Boolean b ? b : Boolean.parseBoolean(String.valueOf(raw));
        Map<String, Object> result = smsAdminService.setOutboundEnabled(enabled);
        auditLogService.log(
                enabled ? "SMS_RESUMED" : "SMS_PAUSED",
                "Sms",
                "outbound",
                enabled ? "SMS outbound resumed by administrator" : "SMS outbound paused by administrator",
                request);
        return ResponseEntity.ok(result);
    }
}
