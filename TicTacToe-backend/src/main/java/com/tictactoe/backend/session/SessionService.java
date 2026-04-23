package com.tictactoe.backend.session;

import com.tictactoe.backend.config.AppProperties;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import io.jsonwebtoken.security.WeakKeyException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.Optional;

/**
 * Issues and verifies session JWTs, and builds the corresponding
 * {@code Set-Cookie} headers.
 *
 * <p>Cookie semantics:
 * <ul>
 *   <li>HttpOnly — not visible to JS, prevents XSS token theft</li>
 *   <li>SameSite=Lax — ties the cookie to same-site navigations, good default
 *       against CSRF for a cookie-auth API</li>
 *   <li>Secure=false in dev — would be <em>true</em> in production (HTTPS only)</li>
 *   <li>Path=/ — sent on every request to the API</li>
 *   <li>Max-Age = TTL — clients and proxies evict expired cookies</li>
 * </ul>
 */
@Service
public class SessionService {

    private final AppProperties appProperties;
    private final Clock clock;
    private final SecretKey key;
    private final Duration ttl;

    public SessionService(AppProperties appProperties, Clock clock) {
        this.appProperties = appProperties;
        this.clock = clock;
        // The unresolved-placeholder check is handled centrally in AppProperties.
        // Here we just need to decode the base64-encoded HMAC key material.
        byte[] secretBytes;
        try {
            secretBytes = Decoders.BASE64.decode(appProperties.session().secret());
        } catch (IllegalArgumentException | io.jsonwebtoken.io.DecodingException e) {
            // jjwt's Decoders.BASE64 throws its own DecodingException (a
            // RuntimeException that does NOT extend IllegalArgumentException),
            // so both branches have to be caught to present a single friendly
            // startup failure instead of a raw stacktrace.
            throw new IllegalStateException(
                    "app.session.secret must be valid base64 (openssl rand -base64 32)", e);
        }
        try {
            this.key = Keys.hmacShaKeyFor(secretBytes); // enforces >= 256-bit
        } catch (WeakKeyException e) {
            throw new IllegalStateException(
                    "app.session.secret decodes to fewer than 32 bytes — regenerate with "
                            + "`openssl rand -base64 32`", e);
        }
        this.ttl = appProperties.session().ttl();
    }

    public String issue(String userId) {
        Instant now = clock.instant();
        return Jwts.builder()
                .subject(userId)
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plus(ttl)))
                .signWith(key, Jwts.SIG.HS256)
                .compact();
    }

    /**
     * @return the subject (user id) if the token is a valid, unexpired session
     *         token. Empty otherwise.
     */
    public Optional<String> parse(String token) {
        try {
            Claims claims = Jwts.parser()
                    .verifyWith(key)
                    .clock(() -> Date.from(clock.instant()))
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();
            return Optional.ofNullable(claims.getSubject());
        } catch (JwtException | IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    public HttpHeaders buildSessionCookieHeader(String jwt) {
        ResponseCookie cookie = ResponseCookie.from(appProperties.session().cookieName(), jwt)
                .httpOnly(true)
                .secure(false) // flip to true in prod (HTTPS only)
                .sameSite("Lax")
                .path("/")
                .maxAge(ttl)
                .build();
        HttpHeaders headers = new HttpHeaders();
        headers.add(HttpHeaders.SET_COOKIE, cookie.toString());
        return headers;
    }

    public HttpHeaders buildExpiringCookieHeader() {
        ResponseCookie cookie = ResponseCookie.from(appProperties.session().cookieName(), "")
                .httpOnly(true)
                .secure(false)
                .sameSite("Lax")
                .path("/")
                .maxAge(0)
                .build();
        HttpHeaders headers = new HttpHeaders();
        headers.add(HttpHeaders.SET_COOKIE, cookie.toString());
        return headers;
    }

    public String cookieName() {
        return appProperties.session().cookieName();
    }
}
