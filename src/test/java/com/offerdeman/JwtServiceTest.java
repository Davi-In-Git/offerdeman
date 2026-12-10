package com.offerdeman;

import com.offerdeman.security.JwtService;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import java.nio.charset.StandardCharsets;
import java.util.Date;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JwtServiceTest {

    // A chave que antes ficava escrita no application.yml (e está no histórico do git): não pode mais forjar logins.
    private static final String CHAVE_ANTIGA_VAZADA = "NE+g9VESKg4Y26glCClKKVjBFma2vzA0u0dfor66j2eL9RQKcFuiRbvVvzEml4R+";

    private static final long UM_DIA = 86_400_000L;

    @Test
    void semChaveForaDeProducaoUsaChaveAleatoriaEFunciona() {
        JwtService jwt = new JwtService("", UM_DIA, new MockEnvironment());
        String token = jwt.generateToken("user-1", "PRESTADOR");
        assertTrue(jwt.isTokenValid(token));
        assertEquals("user-1", jwt.extractUserId(token));
    }

    @Test
    void cadaInicioSemChaveGeraUmaChaveDiferente() {
        JwtService a = new JwtService("", UM_DIA, new MockEnvironment());
        JwtService b = new JwtService("", UM_DIA, new MockEnvironment());
        assertFalse(b.isTokenValid(a.generateToken("user-1", "PRESTADOR")));
    }

    @Test
    void tokenAssinadoComAChaveAntigaVazadaEhRecusado() {
        JwtService jwt = new JwtService("", UM_DIA, new MockEnvironment());
        String forjado = Jwts.builder()
            .subject("qualquer-id-de-admin")
            .claim("role", "ROLE_ADMIN")
            .expiration(new Date(System.currentTimeMillis() + UM_DIA))
            .signWith(Keys.hmacShaKeyFor(CHAVE_ANTIGA_VAZADA.getBytes(StandardCharsets.UTF_8)))
            .compact();
        assertFalse(jwt.isTokenValid(forjado));
    }

    @Test
    void noPerfilProdSemChaveOAppNaoSobe() {
        MockEnvironment prod = new MockEnvironment();
        prod.setActiveProfiles("prod");
        assertThrows(IllegalStateException.class, () -> new JwtService("", UM_DIA, prod));
    }

    @Test
    void chaveCurtaEhRecusada() {
        assertThrows(IllegalStateException.class, () -> new JwtService("curta123", UM_DIA, new MockEnvironment()));
    }

    @Test
    void chaveDefinidaPeloAmbienteFunciona() {
        String chave = "uma-chave-longa-de-teste-com-mais-de-32-caracteres";
        JwtService a = new JwtService(chave, UM_DIA, new MockEnvironment());
        JwtService b = new JwtService(chave, UM_DIA, new MockEnvironment());
        assertTrue(b.isTokenValid(a.generateToken("user-1", "PRESTADOR")));
    }
}
