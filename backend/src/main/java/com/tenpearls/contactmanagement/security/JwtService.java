package com.tenpearls.contactmanagement.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;

@Service
public class JwtService {

    private final SecretKey key;
    private final Duration expiration;

    public JwtService(@Value("${app.jwt.secret}") String secret,
                      @Value("${app.jwt.expiration-minutes:60}") long expirationMinutes) {
        this.key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        this.expiration = Duration.ofMinutes(expirationMinutes);
    }

    public String generateToken(String email) {
        return generateToken(email, 0);
    }

    public String generateToken(String email, int tokenVersion) {
        Instant now = Instant.now();
        return Jwts.builder()
                .subject(email)
                .claim("tv", tokenVersion)
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plus(expiration)))
                .signWith(key)
                .compact();
    }

    public String extractUsername(String token) {
        return parseClaims(token).getSubject();
    }

    public boolean isTokenValid(String token, UserDetails userDetails) {
        Claims claims = parseClaims(token);
        Date expirationDate = claims.getExpiration();
        String subject = claims.getSubject();
        if (subject == null
                || !userDetails.getUsername().equals(subject)
                || expirationDate == null
                || !expirationDate.after(new Date())) {
            return false;
        }
        if (userDetails instanceof UserPrincipal principal) {
            Object rawVersion = claims.get("tv");
            int tokenVersion = rawVersion instanceof Number number ? number.intValue() : 0;
            return tokenVersion == principal.getUser().getTokenVersion();
        }
        return true;
    }

    public long getExpirationSeconds() {
        return expiration.toSeconds();
    }

    private Claims parseClaims(String token) {
        return Jwts.parser()
                .verifyWith(key)
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }
}
