package com.bayport.web;

import com.bayport.auth.RecoveryCodeService;
import com.bayport.entity.User;
import com.bayport.repository.UserRepository;
import com.bayport.security.PasswordPolicy;
import com.bayport.security.StaffAccountRules;
import com.bayport.security.TemporaryAdminService;
import com.bayport.service.AuditLogService;
import com.bayport.service.BayportService;
import com.bayport.service.EmailService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import jakarta.servlet.http.HttpServletRequest;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@RestController
@RequestMapping("/api")
public class UserAccountController {

    private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(UserAccountController.class);
    private final BayportService bayportService;
    private final com.bayport.auth.MfaService mfaService;
    private final UserRepository userRepository;
    private final EmailService emailService;
    private final AuditLogService auditLogService;
    private final RecoveryCodeService recoveryCodeService;
    private final TemporaryAdminService temporaryAdminService;

    public UserAccountController(
            BayportService bayportService,
            com.bayport.auth.MfaService mfaService,
            UserRepository userRepository,
            EmailService emailService,
            AuditLogService auditLogService,
            RecoveryCodeService recoveryCodeService,
            TemporaryAdminService temporaryAdminService
    ) {
        this.bayportService = bayportService;
        this.mfaService = mfaService;
        this.userRepository = userRepository;
        this.emailService = emailService;
        this.auditLogService = auditLogService;
        this.recoveryCodeService = recoveryCodeService;
        this.temporaryAdminService = temporaryAdminService;
    }

    @GetMapping("/users")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<List<User>> listUsers() {
        try {
            List<User> users = bayportService.getAllUsers();
            if (users == null) {
                users = new java.util.ArrayList<>();
            }
            return ResponseEntity.ok()
                    .header("Content-Type", "application/json")
                    .body(users);
        } catch (Exception e) {
            log.error("Error in listUsers", e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(new java.util.ArrayList<>());
        }
    }

    @GetMapping("/users/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<User> getUser(@PathVariable long id) {
        return bayportService.getUserById(id)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    @PostMapping("/users")
    @PreAuthorize("hasRole('ADMIN')")
    public User createUser(@RequestBody User user) {
        if (user.getPassword() != null && !user.getPassword().isBlank()) {
            PasswordPolicy.require(user.getPassword());
        }
        User created = bayportService.saveUser(user);
        if ("admin".equals(StaffAccountRules.canonicalRole(created.getRole()))) {
            temporaryAdminService.retireFactoryAccounts();
        }
        return created;
    }

    @PostMapping("/users/send-otp")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Map<String, Object>> sendUserCreationOtp(@RequestBody Map<String, Object> request) {
        String email = text(request.get("email"));
        String name = text(request.get("name"));
        String username = text(request.get("username"));
        String password = request.get("password") == null ? "" : String.valueOf(request.get("password"));
        String passwordConfirm = request.get("passwordConfirm") == null ? "" : String.valueOf(request.get("passwordConfirm"));
        String role = StaffAccountRules.canonicalRole(text(request.get("role")));
        String phone = digitsOnly(text(request.get("phone")));
        ResponseEntity<Map<String, Object>> invalid = invalidNewAccount(name, username, email, phone, password, passwordConfirm, role);
        if (invalid != null) {
            return invalid;
        }
        if (userRepository.findByUsernameIgnoreCase(username).isPresent()) {
            return ResponseEntity.badRequest().body(Map.of("error", "Username already taken"));
        }
        Optional<User> existing = userRepository.findByEmail(email);
        if (existing.isPresent()) {
            return ResponseEntity.badRequest().body(Map.of("error", "Email is already registered"));
        }
        try {
            com.bayport.auth.MfaService.DeliveryResult sent = mfaService.sendOtpByEmail(email);
            Map<String, Object> body = new HashMap<>();
            body.put("status", "OTP_SENT");
            body.put("emailDelivered", sent.emailDelivered());
            body.put("from", emailService.getConfiguredFrom());
            if (sent.emailDelivered()) {
                String from = emailService.getConfiguredFrom();
                String hint = "A 6-digit code was emailed from " + (from == null || from.isBlank() ? "the clinic mailbox" : from)
                        + ". Check Inbox and Spam for " + email.trim() + ".";
                body.put("message", hint);
            } else {
                body.put("message",
                        "The verification email could not be sent. On desktop, set SPRING_MAIL_PASSWORD (Gmail App Password) in data/mail.env and restart the app.");
            }
            return ResponseEntity.ok(body);
        } catch (ResponseStatusException rse) {
            return ResponseEntity.status(rse.getStatusCode())
                    .body(Map.of("error", rse.getReason() != null ? rse.getReason() : "Request blocked"));
        } catch (Exception e) {
            String detail = e.getMessage() == null || e.getMessage().isBlank() ? "Failed to send OTP" : e.getMessage();
            return ResponseEntity.status(500).body(Map.of("error", detail));
        }
    }

    @PostMapping("/users/verify-otp-create")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<?> verifyOtpAndCreateUser(@RequestBody Map<String, Object> request) {
        String email = text(request.get("email"));
        String otp = text(request.get("otp"));
        String name = text(request.get("name"));
        String username = text(request.get("username"));
        String password = request.get("password") == null ? "" : String.valueOf(request.get("password"));
        String passwordConfirm = request.get("passwordConfirm") == null ? password : String.valueOf(request.get("passwordConfirm"));
        String role = StaffAccountRules.canonicalRole(text(request.get("role")));
        String phone = digitsOnly(text(request.get("phone")));

        if (otp.isBlank()) {
            return ResponseEntity.badRequest().body(Map.of("error", "Enter the 6-digit code from the email"));
        }
        ResponseEntity<Map<String, Object>> invalid = invalidNewAccount(name, username, email, phone, password, passwordConfirm, role);
        if (invalid != null) {
            return invalid;
        }
        if (userRepository.findByUsernameIgnoreCase(username).isPresent()) {
            return ResponseEntity.badRequest().body(Map.of("error", "Username already taken"));
        }
        if (userRepository.findByEmail(email).isPresent()) {
            return ResponseEntity.badRequest().body(Map.of("error", "Email is already registered"));
        }
        if (!mfaService.verifyOtpByEmail(email, otp)) {
            return ResponseEntity.badRequest().body(Map.of("error", "Invalid or expired OTP"));
        }

        try {
            User newUser = new User();
            newUser.setName(name);
            newUser.setFullName(name);
            newUser.setUsername(username);
            newUser.setEmail(email);
            newUser.setPhone(phone);
            newUser.setRole(role);
            newUser.setPassword(password);
            newUser.setActive(true);
            newUser.setMfaEnabled(false);
            newUser.setTotpPrompted(false);
            newUser.setTotpConfirmed(false);
            newUser.setMustChangePassword(false);

            User created = bayportService.saveUser(newUser);

            Map<String, Object> body = new HashMap<>();
            body.put("id", created.getId());
            body.put("name", created.getFullName() != null ? created.getFullName() : created.getName());
            body.put("username", created.getUsername());
            body.put("email", created.getEmail());
            body.put("role", created.getRole());
            body.put("mfaEnabled", false);
            body.put("totpSetupOnFirstLogin", false);
            auditLogService.log("USER_CREATED", "User", String.valueOf(created.getId()), "User created", null);
            // Only a real administrator replaces the temporary admin login.
            // Creating Vet or Front Office must leave the current session alone.
            if ("admin".equals(role)) {
                java.util.List<String> removed = temporaryAdminService.retireFactoryAccounts();
                Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
                String currentUsername = authentication == null ? "" : authentication.getName();
                if (StaffAccountRules.endCurrentSession(currentUsername, removed)) {
                    body.put("signOutRequired", true);
                    body.put("message", "The temporary admin login has been removed. Sign in with the administrator account you just created.");
                }
            }
            return ResponseEntity.ok(body);
        } catch (IllegalArgumentException ex) {
            return ResponseEntity.badRequest().body(Map.of("error", ex.getMessage()));
        } catch (Exception e) {
            log.error("Could not create user", e);
            return ResponseEntity.status(500).body(Map.of("error", "Failed to create user"));
        }
    }

    private static String text(Object value) {
        return value == null ? "" : String.valueOf(value).trim();
    }

    private static String digitsOnly(String value) {
        return value == null ? "" : value.replaceAll("\\D", "");
    }

    /** Rejects an account form before an email code is sent or a user row is saved. */
    private static ResponseEntity<Map<String, Object>> invalidNewAccount(
            String name,
            String username,
            String email,
            String phone,
            String password,
            String passwordConfirm,
            String role) {
        if (name.isBlank() || username.isBlank() || email.isBlank()) {
            return ResponseEntity.badRequest().body(Map.of("error", "All fields are required"));
        }
        if (!email.matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")) {
            return ResponseEntity.badRequest().body(Map.of("error", "Please enter a valid email address"));
        }
        if (!phone.matches("\\d{11}")) {
            return ResponseEntity.badRequest().body(Map.of("error", "Mobile number must be 11 digits"));
        }
        if (!StaffAccountRules.allowed(role)) {
            return ResponseEntity.badRequest().body(Map.of("error", "Choose Admin, Vet, or Front Office."));
        }
        try {
            PasswordPolicy.require(password);
        } catch (IllegalArgumentException ex) {
            return ResponseEntity.badRequest().body(Map.of("error", ex.getMessage()));
        }
        if (!password.equals(passwordConfirm)) {
            return ResponseEntity.badRequest().body(Map.of("error", "Passwords do not match."));
        }
        return null;
    }

    @PutMapping("/users/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<User> updateUser(@PathVariable long id, @RequestBody User user) {
        Optional<User> existingOpt = bayportService.getUserById(id);
        if (existingOpt.isEmpty()) return ResponseEntity.notFound().build();
        String oldRole = existingOpt.get().getRole();
        User updated = bayportService.updateUser(id, user);
        if (oldRole != null && updated.getRole() != null && !oldRole.equalsIgnoreCase(updated.getRole())) {
            auditLogService.log("ROLE_CHANGED", "User", String.valueOf(id), "Role changed", null);
        }
        auditLogService.log("USER_UPDATED", "User", String.valueOf(id), "User updated", null);
        return ResponseEntity.ok(updated);
    }

    @PostMapping("/users/{id}/reset-mfa")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<?> resetMfa(@PathVariable long id, HttpServletRequest request) {
        return bayportService.getUserById(id)
                .map(user -> {
                    user.setTotpSecret(null);
                    user.setTotpConfirmed(false);
                    user.setTotpPrompted(false);
                    user.setTotpLastStep(null);
                    user.setMfaEnabled(true);
                    user.bumpTokenVersion();
                    userRepository.save(user);
                    recoveryCodeService.deleteAll(user.getId());
                    auditLogService.log("MFA_RESET", "User", String.valueOf(id),
                            "Administrator reset MFA", request);
                    return ResponseEntity.ok(Map.of(
                            "status", "OK",
                            "message", "MFA reset. The user must set up Google Authenticator on the next sign-in."
                    ));
                })
                .orElse(ResponseEntity.notFound().build());
    }

    @GetMapping("/users/{id}/password")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<?> getUserPassword(@PathVariable long id) {
        if (bayportService.getUserById(id).isEmpty()) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.status(HttpStatus.GONE)
                .body(Map.of(
                        "error", "Password viewing is disabled for security",
                        "hasPassword", true,
                        "password", ""
                ));
    }

    @PostMapping("/users/{id}/send-edit-otp")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<?> sendEditCredentialsOtp(@PathVariable long id) {
        return bayportService.getUserById(id)
                .map(user -> {
                    if (user.getEmail() == null || user.getEmail().trim().isEmpty()) {
                        return ResponseEntity.badRequest()
                                .body(Map.of("error", "User email is required for OTP"));
                    }
                    try {
                        com.bayport.auth.MfaService.DeliveryResult sent = mfaService.sendMfaCode(user);
                        Map<String, Object> body = new HashMap<>();
                        body.put("status", "OTP_SENT");
                        body.put("emailDelivered", sent.emailDelivered());
                        body.put("message", sent.emailDelivered()
                                ? "A 6-digit code was emailed. Check Inbox and Spam."
                                : "The verification email could not be sent. On desktop, set SPRING_MAIL_PASSWORD (Gmail App Password) in data/mail.env and restart the app.");
                        return ResponseEntity.ok(body);
                    } catch (ResponseStatusException rse) {
                        return ResponseEntity.status(rse.getStatusCode())
                                .body(Map.of("error", rse.getReason() != null ? rse.getReason() : "Request blocked"));
                    } catch (Exception e) {
                        return ResponseEntity.status(500)
                                .body(Map.of("error", "Failed to send OTP"));
                    }
                })
                .orElse(ResponseEntity.notFound().build());
    }

    @PostMapping("/users/{id}/edit-credentials")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<?> editCredentials(@PathVariable long id, @RequestBody Map<String, Object> request) {
        String otp = (String) request.get("otp");
        String username = (String) request.get("username");
        String email = (String) request.get("email");
        String password = (String) request.get("password");

        return bayportService.getUserById(id)
                .map(user -> {
                    if (otp == null || otp.trim().isEmpty()) {
                        return ResponseEntity.badRequest().body(Map.of("error", "OTP is required"));
                    }
                    if (!mfaService.verifyCode(user, otp)) {
                        return ResponseEntity.badRequest().body(Map.of("error", "Invalid or expired OTP"));
                    }
                    try {
                        boolean updated = false;
                        if (username != null && !username.trim().isEmpty() && !username.equals(user.getUsername())) {
                            user.setUsername(username);
                            updated = true;
                        }
                        if (email != null && !email.trim().isEmpty() && !email.equals(user.getEmail())) {
                            Optional<User> existing = userRepository.findByEmail(email);
                            if (existing.isPresent() && !existing.get().getId().equals(id)) {
                                return ResponseEntity.badRequest()
                                        .body(Map.of("error", "Email is already registered to another user"));
                            }
                            user.setEmail(email);
                            updated = true;
                        }
                        if (password != null && !password.trim().isEmpty()) {
                            PasswordPolicy.require(password);
                            user.setPassword(password);
                            user.setMustChangePassword(false);
                            updated = true;
                        }
                        if (updated) {
                            bayportService.updateUser(id, user);
                            auditLogService.log("PASSWORD_CHANGED", "User", String.valueOf(id),
                                    "Credentials updated via admin OTP flow", null);
                            return ResponseEntity.ok(Map.of("success", true, "message", "Credentials updated successfully"));
                        }
                        return ResponseEntity.badRequest().body(Map.of("error", "No changes provided"));
                    } catch (IllegalArgumentException ex) {
                        return ResponseEntity.badRequest().body(Map.of("error", ex.getMessage()));
                    } catch (Exception e) {
                        return ResponseEntity.status(500).body(Map.of("error", "Failed to update credentials"));
                    }
                })
                .orElse(ResponseEntity.notFound().build());
    }

    @PostMapping("/users/{id}/deactivate")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<?> deactivateUser(
            @PathVariable long id,
            @RequestBody(required = false) Map<String, Object> body,
            HttpServletRequest request
    ) {
        return setUserActive(id, false, body, request);
    }

    @PostMapping("/users/{id}/activate")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<?> activateUser(
            @PathVariable long id,
            @RequestBody(required = false) Map<String, Object> body,
            HttpServletRequest request
    ) {
        return setUserActive(id, true, body, request);
    }

    private ResponseEntity<?> setUserActive(
            long id,
            boolean active,
            Map<String, Object> body,
            HttpServletRequest request
    ) {
        Optional<User> existingOpt = bayportService.getUserById(id);
        if (existingOpt.isEmpty()) {
            return ResponseEntity.notFound().build();
        }
        User existing = existingOpt.get();
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (!active && auth != null && existing.getUsername() != null
                && existing.getUsername().equalsIgnoreCase(auth.getName())) {
            return ResponseEntity.badRequest().body(Map.of("error", "You cannot deactivate your own account."));
        }
        if (!active && isLastActiveAdmin(existing)) {
            return ResponseEntity.badRequest().body(Map.of(
                    "error", "Cannot deactivate the last active administrator."));
        }
        if (existing.isActive() == active) {
            return ResponseEntity.ok(Map.of(
                    "success", true,
                    "active", active,
                    "message", active ? "Account is already active." : "Account is already inactive."
            ));
        }
        String rawReason = body != null && body.get("reason") != null ? String.valueOf(body.get("reason")).trim() : "";
        if (rawReason.length() > 500) {
            rawReason = rawReason.substring(0, 500);
        }
        String actor = auth != null && auth.getName() != null ? auth.getName() : "admin";
        // Build a patch so BayportService.updateUser sees the prior active flag correctly.
        User patch = new User();
        patch.setName(existing.getName());
        patch.setFullName(existing.getFullName() != null ? existing.getFullName() : existing.getName());
        patch.setUsername(existing.getUsername());
        patch.setRole(existing.getRole());
        patch.setActive(active);
        User updated = bayportService.updateUser(id, patch);
        updated.setStatusReason(rawReason.isEmpty() ? null : rawReason);
        updated.setStatusChangedAt(java.time.LocalDateTime.now());
        updated.setStatusChangedBy(actor);
        updated = userRepository.save(updated);

        String targetUser = existing.getUsername() != null ? existing.getUsername().trim() : ("#" + id);
        String targetName = existing.getFullName() != null && !existing.getFullName().isBlank()
                ? existing.getFullName().trim()
                : (existing.getName() != null ? existing.getName().trim() : targetUser);
        String reasonSuffix = rawReason.isEmpty() ? "" : (" Reason: " + rawReason);
        String details = active
                ? actor + " activated account \"" + targetUser + "\" (" + targetName + "). Sign-in is allowed again." + reasonSuffix
                : actor + " deactivated account \"" + targetUser + "\" (" + targetName + "). Sign-in is blocked until reactivated." + reasonSuffix;
        auditLogService.log(active ? "USER_ACTIVATED" : "USER_DEACTIVATED", "User",
                targetUser + " (#" + id + ")", details, request);
        Map<String, Object> resp = new HashMap<>();
        resp.put("success", true);
        resp.put("active", updated.isActive());
        resp.put("statusReason", updated.getStatusReason());
        resp.put("statusChangedAt", updated.getStatusChangedAt());
        resp.put("statusChangedBy", updated.getStatusChangedBy());
        resp.put("message", active ? "Account activated." : "Account deactivated.");
        return ResponseEntity.ok(resp);
    }

    private boolean isLastActiveAdmin(User target) {
        if (target == null || !isAdminRole(target.getRole())) {
            return false;
        }
        long activeAdmins = bayportService.getAllUsers().stream()
                .filter(u -> u != null && u.isActive() && isAdminRole(u.getRole()))
                .count();
        return activeAdmins <= 1;
    }

    private static boolean isAdminRole(String role) {
        if (role == null) return false;
        String r = role.trim().toLowerCase();
        return "admin".equals(r) || "administrator".equals(r);
    }

    @DeleteMapping("/users/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<?> deleteUser(@PathVariable long id, HttpServletRequest request) {
        Optional<User> existingOpt = bayportService.getUserById(id);
        if (existingOpt.isEmpty()) return ResponseEntity.notFound().build();
        User existing = existingOpt.get();
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && existing.getUsername() != null
                && existing.getUsername().equalsIgnoreCase(auth.getName())) {
            return ResponseEntity.badRequest().body(Map.of("error", "You cannot delete your own account."));
        }
        if (isLastActiveAdmin(existing)) {
            return ResponseEntity.badRequest().body(Map.of(
                    "error", "Cannot delete the last active administrator."));
        }
        // Soft-disable first so historical records stay linked; then remove the login account.
        if (existing.isActive()) {
            existing.setActive(false);
            bayportService.updateUser(id, existing);
        }
        bayportService.deleteUser(id);
        auditLogService.log("USER_DISABLED", "User", String.valueOf(id), "User deleted", request);
        return ResponseEntity.noContent().build();
    }
}
