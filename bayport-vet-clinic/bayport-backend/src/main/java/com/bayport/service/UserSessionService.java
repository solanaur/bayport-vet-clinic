package com.bayport.service;

import com.bayport.entity.User;
import com.bayport.entity.UserSession;
import com.bayport.repository.UserSessionRepository;
import com.bayport.security.ClientIpResolver;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Service
public class UserSessionService {

    private static final long TOUCH_MIN_SECONDS = 120L;

    private final UserSessionRepository userSessionRepository;
    private final ClientIpResolver clientIpResolver;

    public UserSessionService(UserSessionRepository userSessionRepository, ClientIpResolver clientIpResolver) {
        this.userSessionRepository = userSessionRepository;
        this.clientIpResolver = clientIpResolver;
    }

    @Transactional
    public UserSession openSession(User user, HttpServletRequest request) {
        LocalDateTime now = LocalDateTime.now();
        UserSession session = new UserSession();
        session.setSessionKey(UUID.randomUUID().toString().replace("-", ""));
        session.setUser(user);
        String ua = truncate(header(request, "User-Agent"), 512);
        String deviceId = truncate(header(request, "X-Bayport-Device-Id"), 80);
        session.setUserAgent(ua);
        session.setClientDeviceId(deviceId);
        session.setDeviceLabel(describeDevice(ua, header(request, "X-Bayport-Client"), deviceId));
        session.setIpAddress(truncate(clientIpResolver.resolve(request), 64));
        session.setCreatedAt(now);
        session.setLastSeenAt(now);
        return userSessionRepository.save(session);
    }

    public boolean isActive(String sessionKey) {
        if (sessionKey == null || sessionKey.isBlank()) {
            return true; // legacy JWTs without sid remain valid until expiry / tokenVersion
        }
        return userSessionRepository.findBySessionKey(sessionKey)
                .map(UserSession::isActive)
                .orElse(false);
    }

    @Transactional
    public void touch(String sessionKey) {
        if (sessionKey == null || sessionKey.isBlank()) {
            return;
        }
        userSessionRepository.findBySessionKey(sessionKey).ifPresent(session -> {
            if (!session.isActive()) {
                return;
            }
            LocalDateTime now = LocalDateTime.now();
            if (session.getLastSeenAt() != null
                    && session.getLastSeenAt().plusSeconds(TOUCH_MIN_SECONDS).isAfter(now)) {
                return;
            }
            session.setLastSeenAt(now);
            userSessionRepository.save(session);
        });
    }

    @Transactional
    public void revokeByKey(String sessionKey, String reason) {
        if (sessionKey == null || sessionKey.isBlank()) {
            return;
        }
        userSessionRepository.findBySessionKey(sessionKey).ifPresent(session -> {
            if (session.isActive()) {
                session.setRevokedAt(LocalDateTime.now());
                session.setRevokeReason(truncate(reason != null ? reason : "revoked", 80));
                userSessionRepository.save(session);
            }
        });
    }

    @Transactional
    public Optional<UserSession> revokeById(Long id, String reason) {
        return userSessionRepository.findById(id).map(session -> {
            if (session.isActive()) {
                session.setRevokedAt(LocalDateTime.now());
                session.setRevokeReason(truncate(reason != null ? reason : "admin_revoke", 80));
                userSessionRepository.save(session);
            }
            return session;
        });
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listActiveForAdmin(String currentSessionKey) {
        return userSessionRepository.findActiveWithUser().stream()
                .map(s -> toAdminRow(s, currentSessionKey))
                .toList();
    }

    private Map<String, Object> toAdminRow(UserSession session, String currentSessionKey) {
        User user = session.getUser();
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("id", session.getId());
        row.put("sessionKey", session.getSessionKey());
        row.put("deviceLabel", session.getDeviceLabel());
        row.put("deviceId", session.getClientDeviceId() != null ? session.getClientDeviceId() : "");
        row.put("ipAddress", session.getIpAddress() != null ? session.getIpAddress() : "");
        row.put("createdAt", session.getCreatedAt() != null ? session.getCreatedAt().toString() : null);
        row.put("lastSeenAt", session.getLastSeenAt() != null ? session.getLastSeenAt().toString() : null);
        row.put("current", currentSessionKey != null && currentSessionKey.equals(session.getSessionKey()));
        Map<String, Object> account = new LinkedHashMap<>();
        account.put("id", user != null ? user.getId() : null);
        account.put("username", user != null ? user.getUsername() : "");
        account.put("name", user != null ? user.getFullName() : "");
        account.put("role", user != null ? displayRole(user) : "");
        row.put("account", account);
        return row;
    }

    private static String displayRole(User user) {
        if (user.getRoles() != null && !user.getRoles().isEmpty()) {
            String roleName = user.getRoles().iterator().next().getName();
            return roleName.replace("ROLE_", "").toLowerCase(Locale.ROOT);
        }
        return user.getRole() != null ? user.getRole().toLowerCase(Locale.ROOT) : "";
    }

    static String describeDevice(String userAgent, String clientHint) {
        return describeDevice(userAgent, clientHint, null);
    }

    static String describeDevice(String userAgent, String clientHint, String deviceId) {
        String base;
        if (clientHint != null && !clientHint.isBlank()) {
            String hint = clientHint.trim().toLowerCase(Locale.ROOT);
            if (hint.contains("desktop") || hint.contains("electron")) {
                base = "Bayport Desktop";
            } else {
                base = null;
            }
        } else {
            base = null;
        }
        if (base == null) {
            String ua = userAgent == null ? "" : userAgent;
            String lower = ua.toLowerCase(Locale.ROOT);
            String browser = "Web Browser";
            if (lower.contains("edg/")) browser = "Edge";
            else if (lower.contains("chrome/") && !lower.contains("edg/")) browser = "Chrome";
            else if (lower.contains("safari/") && !lower.contains("chrome/")) browser = "Safari";
            else if (lower.contains("firefox/")) browser = "Firefox";

            String device = "Computer";
            if (lower.contains("iphone")) device = "iPhone";
            else if (lower.contains("ipad")) device = "iPad";
            else if (lower.contains("android")) device = "Android";
            else if (lower.contains("mac os") || lower.contains("macintosh")) device = "Mac";
            else if (lower.contains("windows")) device = "Windows";
            else if (lower.contains("linux")) device = "Linux";

            base = "Computer".equals(device) ? (browser + " — Web Browser") : (device + " · " + browser);
        }
        String suffix = deviceSuffix(deviceId);
        return suffix == null ? base : base + " · " + suffix;
    }

    private static String deviceSuffix(String deviceId) {
        if (deviceId == null || deviceId.isBlank()) {
            return null;
        }
        String cleaned = deviceId.replaceAll("[^A-Za-z0-9]", "");
        if (cleaned.length() < 4) {
            return null;
        }
        return cleaned.substring(cleaned.length() - 4).toUpperCase(Locale.ROOT);
    }

    private static String header(HttpServletRequest request, String name) {
        return request == null ? null : request.getHeader(name);
    }

    private static String truncate(String value, int max) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        return trimmed.length() <= max ? trimmed : trimmed.substring(0, max);
    }
}
