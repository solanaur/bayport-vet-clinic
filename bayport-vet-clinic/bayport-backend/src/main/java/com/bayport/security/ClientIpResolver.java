package com.bayport.security;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Component;

/**
 * Client address for audit logs, login lockouts, sessions, and rate limits.
 * Prefers Cloudflare's connecting IP when present (bayportvc.org), then the address
 * Spring resolved via forward-headers. Does not trust raw multi-hop X-Forwarded-For lists.
 */
@Component
public class ClientIpResolver {

    public String resolve(HttpServletRequest request) {
        if (request == null) {
            return "unknown";
        }
        String cf = firstHop(request.getHeader("CF-Connecting-IP"));
        if (cf != null) {
            return cf;
        }
        String realIp = firstHop(request.getHeader("X-Real-IP"));
        if (realIp != null) {
            return realIp;
        }
        String addr = request.getRemoteAddr();
        if (addr == null || addr.isBlank()) {
            return "unknown";
        }
        return addr.trim();
    }

    private static String firstHop(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String first = raw.split(",", 2)[0].trim();
        return first.isEmpty() ? null : first;
    }
}
