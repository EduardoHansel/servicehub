package com.servicehub.servicehubapi.security;

import com.servicehub.servicehubapi.model.Role;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.io.DecodingException;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.Date;
import java.util.List;
import java.util.Optional;

/**
 * Geração e validação de JSON Web Tokens (RFC 7519) assinados com HMAC-SHA256 (HS256).
 * <p>
 * Claims emitidos: {@code sub} (e-mail), {@code uid} (id do usuário), {@code roles},
 * {@code iss}, {@code iat} e {@code exp}.
 */
@Service
public class JwtService {

    static final String CLAIM_USER_ID = "uid";
    static final String CLAIM_ROLES = "roles";
    static final String CLAIM_LEGACY_ROLE = "role";
    private static final int MIN_KEY_BYTES = 32;

    private final SecretKey key;
    private final long expirationMs;
    private final String issuer;

    public JwtService(@Value("${app.jwt.secret}") String secret,
                      @Value("${app.jwt.expiration-ms:86400000}") long expirationMs,
                      @Value("${app.jwt.issuer:servicehub-api}") String issuer) {
        this.key = buildSigningKey(secret);
        this.expirationMs = expirationMs;
        this.issuer = issuer;
    }

    private static SecretKey buildSigningKey(String secret) {
        if (!StringUtils.hasText(secret)) {
            throw new IllegalStateException("JWT_SECRET não configurado. Defina uma chave com pelo menos 32 bytes.");
        }
        byte[] keyBytes;
        try {
            keyBytes = Decoders.BASE64.decode(secret.strip());
        } catch (DecodingException e) {
            keyBytes = secret.getBytes(StandardCharsets.UTF_8);
        }
        if (keyBytes.length < MIN_KEY_BYTES) {
            throw new IllegalStateException("JWT_SECRET deve ter pelo menos 32 bytes (256 bits) para HS256.");
        }
        return Keys.hmacShaKeyFor(keyBytes);
    }

    public String generateToken(UserPrincipal principal) {
        Date now = new Date();
        return Jwts.builder()
                .issuer(issuer)
                .subject(principal.email())
                .claim(CLAIM_USER_ID, principal.id())
                .claim(CLAIM_ROLES, List.of(principal.role().name()))
                .issuedAt(now)
                .expiration(new Date(now.getTime() + expirationMs))
                .signWith(key, Jwts.SIG.HS256)
                .compact();
    }

    /**
     * Valida assinatura, emissor e expiração. Retorna vazio para qualquer token inválido.
     */
    public Optional<UserPrincipal> parseToken(String token) {
        try {
            Claims claims = Jwts.parser()
                    .verifyWith(key)
                    .requireIssuer(issuer)
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();

            Long userId = claims.get(CLAIM_USER_ID, Long.class);
            Role role = extractRole(claims);
            return Optional.of(UserPrincipal.fromToken(userId, claims.getSubject(), role));
        } catch (JwtException | IllegalArgumentException | NullPointerException e) {
            return Optional.empty();
        }
    }

    private static Role extractRole(Claims claims) {
        Object rolesObj = claims.get(CLAIM_ROLES);
        if (rolesObj instanceof Collection<?> roles && !roles.isEmpty()) {
            Object first = roles.iterator().next();
            if (first != null) {
                return Role.valueOf(first.toString().replace("ROLE_", ""));
            }
        }
        String legacyRole = claims.get(CLAIM_LEGACY_ROLE, String.class);
        if (legacyRole != null) {
            return Role.valueOf(legacyRole.replace("ROLE_", ""));
        }
        throw new IllegalArgumentException("Claim de papel ausente no token");
    }

    public long getExpirationSeconds() {
        return expirationMs / 1000;
    }
}
