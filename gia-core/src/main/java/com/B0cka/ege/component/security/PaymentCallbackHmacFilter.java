package com.B0cka.ege.component.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.util.matcher.AntPathRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.web.filter.OncePerRequestFilter;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;

public final class PaymentCallbackHmacFilter extends OncePerRequestFilter {
    public static final String PATH = "/api/internal/payments/callback";
    public static final String RAW_BODY_ATTRIBUTE =
            PaymentCallbackHmacFilter.class.getName() + ".rawBody";

    private static final int MAX_BODY_BYTES = 64 * 1024;
    private static final RequestMatcher MATCHER =
            new AntPathRequestMatcher(PATH, HttpMethod.POST.name());

    private final byte[] secret;
    private final Duration maxAge;
    private final Clock clock;

    public PaymentCallbackHmacFilter(String secret, Duration maxAge, Clock clock) {
        this.secret = secret.getBytes(StandardCharsets.UTF_8);
        this.maxAge = maxAge;
        this.clock = clock;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !MATCHER.matches(request);
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain chain
    ) throws ServletException, IOException {
        byte[] body = request.getInputStream().readNBytes(MAX_BODY_BYTES + 1);
        if (body.length > MAX_BODY_BYTES) {
            response.sendError(HttpServletResponse.SC_REQUEST_ENTITY_TOO_LARGE);
            return;
        }

        String timestamp = request.getHeader("X-Payment-Timestamp");
        String signature = request.getHeader("X-Payment-Signature");
        if (!fresh(timestamp) || !validSignature(timestamp, body, signature)) {
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.getWriter().write("{\"error\":\"unauthorized\"}");
            return;
        }

        request.setAttribute(RAW_BODY_ATTRIBUTE, body);

        var authority = new SimpleGrantedAuthority("INTERNAL_PAYMENT");
        var authentication = new UsernamePasswordAuthenticationToken(
                "payment-service", null, List.of(authority));
        SecurityContext previous = SecurityContextHolder.getContext();
        SecurityContext verified = SecurityContextHolder.createEmptyContext();
        verified.setAuthentication(authentication);
        SecurityContextHolder.setContext(verified);
        try {
            chain.doFilter(request, response);
        } finally {
            SecurityContextHolder.setContext(previous);
        }
    }

    private boolean fresh(String raw) {
        try {
            Instant sentAt = Instant.ofEpochSecond(Long.parseLong(raw));
            return Duration.between(sentAt, clock.instant())
                    .abs()
                    .compareTo(maxAge) <= 0;
        } catch (RuntimeException invalidTimestamp) {
            return false;
        }
    }

    private boolean validSignature(String timestamp, byte[] body, String raw) {
        if (timestamp == null || raw == null
                || raw.length() != 67
                || !raw.startsWith("v1=")) {
            return false;
        }
        byte[] provided;
        try {
            provided = HexFormat.of().parseHex(raw.substring(3));
        } catch (IllegalArgumentException invalidHex) {
            return false;
        }

        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret, "HmacSHA256"));
            mac.update(timestamp.getBytes(StandardCharsets.US_ASCII));
            mac.update((byte) '.');
            byte[] expected = mac.doFinal(body);
            return MessageDigest.isEqual(expected, provided);
        } catch (GeneralSecurityException impossible) {
            throw new IllegalStateException("HMAC-SHA256 is unavailable", impossible);
        }
    }
}
