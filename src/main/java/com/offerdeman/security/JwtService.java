package com.offerdeman.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Date;
import java.util.UUID;

@Service
public class JwtService {

    private static final Logger log = LoggerFactory.getLogger(JwtService.class);
    private static final int TAMANHO_MINIMO_CHAVE = 32;

    private final SecretKey secretKey;
    private final long expiration;

    public JwtService(
            @Value("${jwt.secret:}") String secret,
            @Value("${jwt.expiration}") long expiration,
            Environment environment
    ) {
        this.secretKey = Keys.hmacShaKeyFor(definirChave(secret, environment).getBytes(StandardCharsets.UTF_8));
        this.expiration = expiration;
    }

    // A chave nunca fica escrita no código: vem da variável JWT_SECRET. Sem ela, no perfil "prod" o app
    // não sobe; fora dele usa uma chave aleatória que vale só até reiniciar (os logins somem junto).
    private static String definirChave(String secret, Environment environment) {
        if (secret == null || secret.isBlank()) {
            if (environment.acceptsProfiles(Profiles.of("prod"))) {
                throw new IllegalStateException("JWT_SECRET não definido: no perfil prod a chave dos logins é obrigatória");
            }
            byte[] aleatoria = new byte[48];
            new SecureRandom().nextBytes(aleatoria);
            log.warn("JWT_SECRET não definido: usando uma chave aleatória temporária. Os logins deixam de valer ao reiniciar. "
                + "Em produção, defina a variável JWT_SECRET.");
            return Base64.getEncoder().encodeToString(aleatoria);
        }
        if (secret.length() < TAMANHO_MINIMO_CHAVE) {
            throw new IllegalStateException("JWT_SECRET muito curto: use pelo menos " + TAMANHO_MINIMO_CHAVE + " caracteres");
        }
        return secret;
    }

    /** Token sem sessão registrada (emitido antes de "Meus dispositivos"); os logins usam SessaoService.abrir. */
    public String generateToken(String userId, String role) {
        return generateToken(userId, role, null);
    }

    public String generateToken(String userId, String role, UUID sessaoId) {
        Date now = new Date();
        return Jwts.builder()
            .subject(userId)
            .claim("role", role)
            .claim("sid", sessaoId == null ? null : sessaoId.toString())
            .issuedAt(now)
            .expiration(new Date(now.getTime() + expiration))
            .signWith(secretKey)
            .compact();
    }

    /** Momento em que o token foi emitido (claim iat, em segundos). */
    public java.time.Instant extractEmitidoEm(String token) {
        Date iat = getClaims(token).getIssuedAt();
        return iat == null ? null : iat.toInstant();
    }

    /** Sessão do token (claim sid), ou null nos emitidos antes de "Meus dispositivos". */
    public UUID extractSessaoId(String token) {
        String sid = getClaims(token).get("sid", String.class);
        return sid == null ? null : UUID.fromString(sid);
    }

    public long getExpiration() {
        return expiration;
    }

    public String extractUserId(String token) {
        return getClaims(token).getSubject();
    }

    public boolean isTokenValid(String token) {
        try {
            getClaims(token);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private Claims getClaims(String token) {
        return Jwts.parser()
            .verifyWith(secretKey)
            .build()
            .parseSignedClaims(token)
            .getPayload();
    }
}
