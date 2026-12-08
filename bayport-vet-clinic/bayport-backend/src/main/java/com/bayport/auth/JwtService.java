package com.bayport.auth;

import com.bayport.security.SecretRequirements;
import com.bayport.security.TokenScopes;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtParser;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.util.Date;
import java.util.function.Function;

@Service
public class JwtService {

    /** Login OTP window — long enough to check email and resend without re-entering password. */
    public static final long MFA_TOKEN_MS = 15L * 60L * 1000L;
    public static final long MFA_SETUP_TOKEN_MS = 20L * 60L * 1000L;
    /** Tolerate minor Render / client clock drift so near-expiry tokens do not 500. */
    public static final long CLOCK_SKEW_SECONDS = 60L;

    private final SecretKey signingKey;
    private final long expirationMs;
    private final JwtParser parser;

    public JwtService(
            @Value("${jwt.secret:}") String secret,
            @Value("${jwt.expiration:28800000}") long expirationMs) {
        byte[] keyBytes = SecretRequirements.requireAtLeast32Bytes(secret, "JWT_SECRET");
        this.signingKey = Keys.hmacShaKeyFor(keyBytes);
        this.expirationMs = expirationMs;
        this.parser = Jwts.parser()
                .verifyWith(signingKey)
                .clockSkewSeconds(CLOCK_SKEW_SECONDS)
                .build();
    }

    public String generateAccessToken(String username, int tokenVersion) {
        return generateAccessToken(username, tokenVersion, null);
    }

    public String generateAccessToken(String username, int tokenVersion, String sessionKey) {
        return build(username, TokenScopes.ACCESS, expirationMs, tokenVersion, sessionKey);
    }

    public String generateMfaToken(String username) {
        return build(username, TokenScopes.MFA, MFA_TOKEN_MS, null, null);
    }

    public String generateMfaSetupToken(String username) {
        return build(username, TokenScopes.MFA_SETUP, MFA_SETUP_TOKEN_MS, null, null);
    }

    public String extractSessionKey(String token) {
        return extractClaim(token, claims -> claims.get("sid", String.class));
    }

    public String extractUsername(String token) {
        return extractClaim(token, Claims::getSubject);
    }

    public String extractScope(String token) {
        return extractClaim(token, claims -> claims.get("scope", String.class));
    }

    public Integer extractTokenVersion(String token) {
        Object value = extractClaim(token, claims -> claims.get("tv"));
        if (value instanceof Number number) {
            return number.intValue();
        }
        return null;
    }

    public Date extractExpiration(String token) {
        return extractClaim(token, Claims::getExpiration);
    }

    public <T> T extractClaim(String token, Function<Claims, T> claimsResolver) {
        final Claims claims = extractAllClaims(token);
        return claimsResolver.apply(claims);
    }

    public boolean isTokenExpired(String token) {
        Date exp = extractExpiration(token);
        if (exp == null) {
            return true;
        }
        // Mirror parser skew: still valid until exp + skew.
        long skewMs = CLOCK_SKEW_SECONDS * 1000L;
        return exp.getTime() + skewMs < System.currentTimeMillis();
    }

    public boolean isAccessTokenValid(String token, String username, int currentVersion) {
        if (username == null || !username.equals(extractUsername(token))) {
            return false;
        }
        if (isTokenExpired(token)) {
            return false;
        }
        if (!TokenScopes.ACCESS.equals(extractScope(token))) {
            return false;
        }
        Integer version = extractTokenVersion(token);
        return version != null && version == currentVersion;
    }

    public boolean isScopedTokenValid(String token, String expectedScope) {
        if (token == null || token.isBlank() || expectedScope == null) {
            return false;
        }
        try {
            if (isTokenExpired(token)) {
                return false;
            }
            String username = extractUsername(token);
            return username != null && !username.isBlank() && expectedScope.equals(extractScope(token));
        } catch (RuntimeException ex) {
            return false;
        }
    }

    private String build(String username, String scope, long ttlMs, Integer tokenVersion, String sessionKey) {
        var builder = Jwts.builder()
                .subject(username)
                .claim("scope", scope)
                .issuedAt(new Date())
                .expiration(new Date(System.currentTimeMillis() + ttlMs));
        if (tokenVersion != null) {
            builder.claim("tv", tokenVersion);
        }
        if (sessionKey != null && !sessionKey.isBlank()) {
            builder.claim("sid", sessionKey);
        }
        return builder.signWith(signingKey).compact();
    }

    /**
     * Parse claims without turning an expired token into an unhandled 500.
     * Expired tokens still yield claims so callers can return a clean 401.
     */
    private Claims extractAllClaims(String token) {
        try {
            return parser.parseSignedClaims(token).getPayload();
        } catch (ExpiredJwtException expired) {
            return expired.getClaims();
        }
    }
}
