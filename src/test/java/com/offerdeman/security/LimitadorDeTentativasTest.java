package com.offerdeman.security;

import com.offerdeman.exception.MuitasTentativasException;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Regras do "firewall" de tentativas, com um relógio controlado pelo teste. */
class LimitadorDeTentativasTest {

    static final String IP = "203.0.113.7";
    static final String EMAIL = "maria@email.com";

    /** Relógio que só anda quando o teste manda. */
    static class RelogioDeTeste extends Clock {
        Instant agora = Instant.parse("2026-12-21T12:00:00Z");

        void andar(Duration d) {
            agora = agora.plus(d);
        }

        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return this; }
        @Override public Instant instant() { return agora; }
    }

    final RelogioDeTeste relogio = new RelogioDeTeste();
    final LimitadorDeTentativas limitador = new LimitadorDeTentativas(relogio);

    private void errarSenha(int vezes, String email, String ip) {
        for (int i = 0; i < vezes; i++) {
            limitador.verificarLogin(email, ip);
            limitador.registrarFalhaLogin(email, ip);
        }
    }

    @Test
    void quatroErrosAindaDeixamTentar() {
        errarSenha(4, EMAIL, IP);
        assertDoesNotThrow(() -> limitador.verificarLogin(EMAIL, IP));
    }

    @Test
    void cincoErrosBloqueiamOEmailPor15Minutos() {
        errarSenha(5, EMAIL, IP);

        MuitasTentativasException e = assertThrows(MuitasTentativasException.class,
            () -> limitador.verificarLogin(EMAIL, IP));
        assertEquals(15 * 60, e.getSegundosParaTentarDeNovo());
        // Vale para o e-mail mesmo vindo de outro IP (o ataque não escapa trocando de rede)
        assertThrows(MuitasTentativasException.class, () -> limitador.verificarLogin(EMAIL, "198.51.100.1"));
        // E maiúsculas/espaços não driblam o bloqueio
        assertThrows(MuitasTentativasException.class, () -> limitador.verificarLogin("  Maria@Email.COM ", IP));

        relogio.andar(Duration.ofMinutes(14));
        assertThrows(MuitasTentativasException.class, () -> limitador.verificarLogin(EMAIL, IP));
        relogio.andar(Duration.ofMinutes(1));
        assertDoesNotThrow(() -> limitador.verificarLogin(EMAIL, IP));
    }

    @Test
    void bloqueioSeguidoDobraOTempo() {
        errarSenha(5, EMAIL, IP);
        relogio.andar(Duration.ofMinutes(15));
        errarSenha(5, EMAIL, IP);

        MuitasTentativasException e = assertThrows(MuitasTentativasException.class,
            () -> limitador.verificarLogin(EMAIL, IP));
        assertEquals(30 * 60, e.getSegundosParaTentarDeNovo());
    }

    @Test
    void loginCertoZeraOsErrosDoEmail() {
        errarSenha(4, EMAIL, IP);
        limitador.registrarSucessoLogin(EMAIL);
        errarSenha(4, EMAIL, IP);
        assertDoesNotThrow(() -> limitador.verificarLogin(EMAIL, IP));
    }

    @Test
    void errosEspalhadosNoTempoNaoBloqueiam() {
        errarSenha(4, EMAIL, IP);
        relogio.andar(Duration.ofMinutes(16)); // a janela de 15 min passou
        errarSenha(4, EMAIL, IP);
        assertDoesNotThrow(() -> limitador.verificarLogin(EMAIL, IP));
    }

    @Test
    void ipQueTentaMuitosEmailsDiferentesEBloqueado() {
        for (int i = 0; i < LimitadorDeTentativas.MAX_ERROS_LOGIN_POR_IP; i++) {
            errarSenha(1, "pessoa" + i + "@email.com", IP);
        }
        assertThrows(MuitasTentativasException.class, () -> limitador.verificarLogin("outra@email.com", IP));
        assertDoesNotThrow(() -> limitador.verificarLogin("outra@email.com", "198.51.100.1"));
    }

    @Test
    void consumirRecusaDepoisDoLimiteEVoltaNaProximaJanela() {
        for (int i = 0; i < 3; i++) {
            limitador.consumir("ia", "usuario-1", 3, Duration.ofHours(1));
        }
        MuitasTentativasException e = assertThrows(MuitasTentativasException.class,
            () -> limitador.consumir("ia", "usuario-1", 3, Duration.ofHours(1)));
        assertEquals(3600, e.getSegundosParaTentarDeNovo());
        // Outra pessoa e outra ação têm contadores próprios
        assertDoesNotThrow(() -> limitador.consumir("ia", "usuario-2", 3, Duration.ofHours(1)));
        assertDoesNotThrow(() -> limitador.consumir("upload", "usuario-1", 3, Duration.ofHours(1)));

        relogio.andar(Duration.ofHours(1));
        assertDoesNotThrow(() -> limitador.consumir("ia", "usuario-1", 3, Duration.ofHours(1)));
    }

    @Test
    void limpezaApagaRegistrosVencidosMasGuardaBloqueados() {
        limitador.consumir("ia", "usuario-1", 3, Duration.ofMinutes(1));
        errarSenha(5, EMAIL, IP);
        relogio.andar(Duration.ofHours(2));
        limitador.limparVencidos();
        // o contador da IA (sem bloqueio) sumiu; o do e-mail bloqueado é guardado por 24 h
        assertEquals(1, limitador.tamanho());
        relogio.andar(Duration.ofHours(25));
        limitador.limparVencidos();
        assertEquals(0, limitador.tamanho());
    }

    @Test
    void emailNoLogAparecePelaMetade() {
        assertEquals("m***@email.com", LimitadorDeTentativas.mascararEmail("maria@email.com"));
        assertEquals("***", LimitadorDeTentativas.mascararEmail("sem-arroba"));
    }
}
