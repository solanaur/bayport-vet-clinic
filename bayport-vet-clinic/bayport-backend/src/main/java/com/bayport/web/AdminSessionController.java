package com.bayport.web;

import com.bayport.auth.JwtService;
import com.bayport.service.AuditLogService;
import com.bayport.service.UserSessionService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/admin/sessions")
@PreAuthorize("hasRole('ADMIN')")
public class AdminSessionController {

    private final UserSessionService userSessionService;
    private final JwtService jwtService;
    private final AuditLogService auditLogService;

    public AdminSessionController(
            UserSessionService userSessionService,
            JwtService jwtService,
            AuditLogService auditLogService) {
        this.userSessionService = userSessionService;
        this.jwtService = jwtService;
        this.auditLogService = auditLogService;
    }

    @GetMapping
    public Map<String, Object> list(HttpServletRequest request) {
        String currentKey = currentSessionKey(request);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("sessions", userSessionService.listActiveForAdmin(currentKey));
        body.put("currentSessionKey", currentKey);
        return body;
    }

    @PostMapping("/{id}/revoke")
    public ResponseEntity<?> revoke(@PathVariable Long id, HttpServletRequest request) {
        return userSessionService.revokeById(id, "admin_sign_out")
                .map(session -> {
                    auditLogService.log(
                            "SESSION_REVOKED",
                            "UserSession",
                            String.valueOf(session.getId()),
                            "Admin signed out device: " + session.getDeviceLabel(),
                            request);
                    Map<String, Object> body = new LinkedHashMap<>();
                    body.put("status", "OK");
                    body.put("id", session.getId());
                    body.put("revoked", !session.isActive());
                    return ResponseEntity.ok(body);
                })
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    private String currentSessionKey(HttpServletRequest request) {
        String header = request.getHeader("Authorization");
        if (header == null || !header.startsWith("Bearer ")) {
            return null;
        }
        try {
            return jwtService.extractSessionKey(header.substring(7).trim());
        } catch (RuntimeException ex) {
            return null;
        }
    }
}
