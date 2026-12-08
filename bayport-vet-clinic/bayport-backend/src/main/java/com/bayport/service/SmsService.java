package com.bayport.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Outbound SMS for MFA codes, reminders, and clinic announcements.
 * Stays idle until API credentials are set. Admins can pause outbound
 * without removing the Semaphore API key.
 */
@Service
public class SmsService {

    private static final Logger log = LoggerFactory.getLogger(SmsService.class);

    public record SmsResult(boolean accepted, String detail) {}

    private final boolean envEnabled;
    private final String provider;
    private final String apiKey;
    private final String apiSecret;
    private final String sender;
    private final String accountSid;
    private final String endpoint;
    private final SmsControlStore controlStore;
    private final ObjectMapper objectMapper;
    private final AtomicLong acceptedCount = new AtomicLong();
    private final AtomicLong failedCount = new AtomicLong();
    private final Instant startedAt = Instant.now();
    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(8))
            .build();
    /** Semaphore account/sendernames are limited to ~2 calls/min — cache aggressively. */
    private final Object providerCacheLock = new Object();
    private Map<String, Object> cachedAccount;
    private Instant cachedAccountAt;
    private List<Map<String, Object>> cachedMessages = List.of();
    private Instant cachedMessagesAt;
    private static final Duration ACCOUNT_CACHE_TTL = Duration.ofSeconds(75);
    private static final Duration MESSAGES_CACHE_TTL = Duration.ofSeconds(45);

    public SmsService(
            @Value("${bayport.sms.enabled:false}") boolean enabled,
            @Value("${bayport.sms.provider:semaphore}") String provider,
            @Value("${bayport.sms.api-key:}") String apiKey,
            @Value("${bayport.sms.api-secret:}") String apiSecret,
            @Value("${bayport.sms.sender:Bayport}") String sender,
            @Value("${bayport.sms.account-sid:}") String accountSid,
            @Value("${bayport.sms.endpoint:}") String endpoint,
            SmsControlStore controlStore,
            ObjectMapper objectMapper) {
        this.envEnabled = enabled;
        this.provider = provider == null ? "semaphore" : provider.trim().toLowerCase();
        this.apiKey = apiKey == null ? "" : apiKey.trim();
        this.apiSecret = apiSecret == null ? "" : apiSecret.trim();
        this.sender = sender == null || sender.isBlank() ? "Bayport" : sender.trim();
        this.accountSid = accountSid == null ? "" : accountSid.trim();
        this.endpoint = endpoint == null ? "" : endpoint.trim();
        this.controlStore = controlStore;
        this.objectMapper = objectMapper;
    }

    /** True when sms.env / env vars have a usable provider key. */
    public boolean isEnvConfigured() {
        if (!envEnabled || apiKey.isBlank()) {
            return false;
        }
        return switch (provider) {
            case "twilio" -> !accountSid.isBlank() && !apiSecret.isBlank() && !sender.isBlank();
            case "http", "generic" -> !endpoint.isBlank();
            default -> true;
        };
    }

    /** True when credentials exist and outbound is not paused by admin. */
    public boolean isConfigured() {
        return isEnvConfigured() && controlStore.isOutboundEnabled();
    }

    public boolean isOutboundEnabled() {
        return controlStore.isOutboundEnabled();
    }

    public void setOutboundEnabled(boolean enabled) {
        controlStore.setOutboundEnabled(enabled);
    }

    public boolean isEnvFlagOn() {
        return envEnabled;
    }

    public String getSender() {
        return sender;
    }

    public String describeProvider() {
        if (!isEnvConfigured()) {
            return "not-configured";
        }
        return provider;
    }

    public long acceptedSinceStart() {
        return acceptedCount.get();
    }

    public long failedSinceStart() {
        return failedCount.get();
    }

    public Instant startedAt() {
        return startedAt;
    }

    public SmsResult sendVerificationCode(String phone, String code) {
        String text = "Bayport Veterinary Clinic verification code: " + code
                + ". It expires in 5 minutes. Do not share this code.";
        return send(phone, text);
    }

    public SmsResult sendAnnouncement(String phone, String message) {
        String text = message == null ? "" : message.trim();
        if (text.isEmpty()) {
            return new SmsResult(false, "Message is empty");
        }
        if (!text.toLowerCase().contains("bayport")) {
            text = "Bayport Veterinary Clinic: " + text;
        }
        return send(phone, text);
    }

    public SmsResult send(String phone, String message) {
        if (!isEnvConfigured()) {
            return new SmsResult(false, "SMS is not configured");
        }
        if (!controlStore.isOutboundEnabled()) {
            return new SmsResult(false, "SMS outbound is paused by an administrator");
        }
        String normalized = normalizePhone(phone);
        if (normalized.length() < 10) {
            return new SmsResult(false, "Invalid mobile number");
        }
        try {
            HttpResponse<String> response = switch (provider) {
                case "twilio" -> postTwilio(normalized, message);
                case "http", "generic" -> postGeneric(normalized, message);
                default -> postSemaphore(normalized, message);
            };
            boolean ok = response.statusCode() >= 200 && response.statusCode() < 300;
            if (!ok) {
                failedCount.incrementAndGet();
                log.warn("SMS provider {} rejected {} (HTTP {})", provider, mask(normalized), response.statusCode());
                return new SmsResult(false, "SMS provider returned HTTP " + response.statusCode());
            }
            acceptedCount.incrementAndGet();
            log.info("SMS accepted by {} for {}", provider, mask(normalized));
            return new SmsResult(true, "sent");
        } catch (Exception e) {
            failedCount.incrementAndGet();
            log.warn("SMS send failed for {}: {}", mask(normalized), e.getMessage());
            return new SmsResult(false, e.getMessage() == null ? "SMS send failed" : e.getMessage());
        }
    }

    /** Digits only, Philippine mobiles stored as 09… become 63…. */
    public static String normalizePhone(String raw) {
        if (raw == null) {
            return "";
        }
        String digits = raw.replaceAll("\\D", "");
        if (digits.startsWith("00")) {
            digits = digits.substring(2);
        }
        if (digits.startsWith("0") && digits.length() == 11) {
            digits = "63" + digits.substring(1);
        } else if (digits.startsWith("9") && digits.length() == 10) {
            digits = "63" + digits;
        }
        return digits;
    }

    public Map<String, Object> providerAccount() {
        synchronized (providerCacheLock) {
            if (cachedAccount != null && cachedAccountAt != null
                    && Instant.now().isBefore(cachedAccountAt.plus(ACCOUNT_CACHE_TTL))) {
                Map<String, Object> cached = new LinkedHashMap<>(cachedAccount);
                cached.put("cached", true);
                return cached;
            }
        }

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("provider", provider);
        out.put("reachable", false);
        out.put("cached", false);
        if (!isEnvConfigured() || !"semaphore".equals(provider)) {
            out.put("detail", isEnvConfigured()
                    ? "Live account lookup is available for Semaphore only."
                    : "Configure Semaphore credentials first.");
            return out;
        }
        try {
            HttpResponse<String> response = getSemaphore("https://api.semaphore.co/api/v4/account");
            if (response.statusCode() == 429) {
                out.put("detail", "Semaphore rate limit (account lookup is ~2/min). Wait about a minute, then Refresh.");
                out.put("rateLimited", true);
                // Keep serving last good snapshot if we have one.
                synchronized (providerCacheLock) {
                    if (cachedAccount != null && Boolean.TRUE.equals(cachedAccount.get("reachable"))) {
                        Map<String, Object> stale = new LinkedHashMap<>(cachedAccount);
                        stale.put("cached", true);
                        stale.put("stale", true);
                        stale.put("detail", "Showing last known balance — Semaphore rate-limited a fresh lookup.");
                        return stale;
                    }
                }
                return out;
            }
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                out.put("detail", "Semaphore account returned HTTP " + response.statusCode());
                return out;
            }
            Map<String, Object> account = objectMapper.readValue(response.body(), new TypeReference<>() {});
            out.put("reachable", true);
            out.put("accountId", account.get("account_id"));
            out.put("accountName", account.get("account_name"));
            out.put("status", account.get("status"));
            out.put("creditBalance", account.get("credit_balance"));
            out.put("senderNames", fetchSenderNames());
            synchronized (providerCacheLock) {
                cachedAccount = new LinkedHashMap<>(out);
                cachedAccountAt = Instant.now();
            }
            return out;
        } catch (Exception ex) {
            out.put("detail", ex.getMessage() == null ? "Could not reach Semaphore" : ex.getMessage());
            return out;
        }
    }

    public List<Map<String, Object>> recentProviderMessages(int limit) {
        if (!isEnvConfigured() || !"semaphore".equals(provider)) {
            return List.of();
        }
        synchronized (providerCacheLock) {
            if (cachedMessagesAt != null && Instant.now().isBefore(cachedMessagesAt.plus(MESSAGES_CACHE_TTL))) {
                return cachedMessages;
            }
        }
        int capped = Math.max(1, Math.min(limit, 50));
        try {
            HttpResponse<String> response = getSemaphore(
                    "https://api.semaphore.co/api/v4/messages?limit=" + capped + "&page=1");
            if (response.statusCode() == 429) {
                synchronized (providerCacheLock) {
                    return cachedMessages;
                }
            }
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                return List.of();
            }
            List<Map<String, Object>> raw = objectMapper.readValue(response.body(), new TypeReference<>() {});
            List<Map<String, Object>> rows = new ArrayList<>();
            for (Map<String, Object> item : raw) {
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("messageId", item.get("message_id"));
                row.put("recipient", mask(String.valueOf(item.getOrDefault("recipient", ""))));
                row.put("message", truncate(String.valueOf(item.getOrDefault("message", "")), 120));
                row.put("senderName", item.get("sender_name"));
                row.put("network", item.get("network"));
                row.put("status", item.get("status"));
                row.put("type", item.get("type"));
                row.put("createdAt", item.get("created_at"));
                rows.add(row);
            }
            synchronized (providerCacheLock) {
                cachedMessages = List.copyOf(rows);
                cachedMessagesAt = Instant.now();
            }
            return rows;
        } catch (Exception ex) {
            log.warn("Could not load Semaphore message history: {}", ex.getMessage());
            return List.of();
        }
    }

    private List<Map<String, Object>> fetchSenderNames() {
        try {
            HttpResponse<String> response = getSemaphore("https://api.semaphore.co/api/v4/account/sendernames");
            if (response.statusCode() == 429 || response.statusCode() < 200 || response.statusCode() >= 300) {
                return List.of();
            }
            List<Map<String, Object>> raw = objectMapper.readValue(response.body(), new TypeReference<>() {});
            List<Map<String, Object>> rows = new ArrayList<>();
            for (Map<String, Object> item : raw) {
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("name", item.get("name"));
                row.put("status", item.get("status"));
                rows.add(row);
            }
            return rows;
        } catch (Exception ex) {
            return List.of();
        }
    }

    private HttpResponse<String> getSemaphore(String url) throws Exception {
        String sep = url.contains("?") ? "&" : "?";
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(url + sep + "apikey=" + url(apiKey)))
                .timeout(Duration.ofSeconds(12))
                .GET()
                .build();
        return httpClient.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> postSemaphore(String number, String message) throws Exception {
        String body = form(
                "apikey", apiKey,
                "number", number,
                "message", message,
                "sendername", sender);
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create("https://api.semaphore.co/api/v4/messages"))
                .timeout(Duration.ofSeconds(12))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();
        return httpClient.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> postTwilio(String number, String message) throws Exception {
        String to = number.startsWith("+") ? number : "+" + number;
        String from = sender.startsWith("+") || sender.startsWith("09") ? sender : sender;
        String body = form("To", to, "From", from, "Body", message);
        String basic = Base64.getEncoder().encodeToString((accountSid + ":" + apiSecret).getBytes(StandardCharsets.UTF_8));
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create("https://api.twilio.com/2010-04-01/Accounts/" + url(accountSid) + "/Messages.json"))
                .timeout(Duration.ofSeconds(12))
                .header("Authorization", "Basic " + basic)
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();
        return httpClient.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> postGeneric(String number, String message) throws Exception {
        String json = "{\"to\":\"" + escapeJson(number) + "\",\"message\":\"" + escapeJson(message) + "\"}";
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(endpoint))
                .timeout(Duration.ofSeconds(12))
                .header("Authorization", "Bearer " + apiKey)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json))
                .build();
        return httpClient.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private static String form(String... pairs) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i + 1 < pairs.length; i += 2) {
            if (out.length() > 0) {
                out.append('&');
            }
            out.append(url(pairs[i])).append('=').append(url(pairs[i + 1]));
        }
        return out.toString();
    }

    private static String url(String value) {
        return URLEncoder.encode(value == null ? "" : value, StandardCharsets.UTF_8);
    }

    private static String escapeJson(String value) {
        return value.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n").replace("\r", "");
    }

    private static String mask(String number) {
        String digits = number == null ? "" : number.replaceAll("\\D", "");
        if (digits.length() <= 4) {
            return "****";
        }
        return "…" + digits.substring(digits.length() - 4);
    }

    private static String truncate(String value, int max) {
        if (value == null) {
            return "";
        }
        String trimmed = value.trim();
        if (trimmed.length() <= max) {
            return trimmed;
        }
        return trimmed.substring(0, Math.max(0, max - 1)) + "…";
    }
}
