package com.offerdeman;

import com.offerdeman.model.Agendamento;
import com.offerdeman.service.AntiFuroRegras;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Regras de horário do Anti-furo, com datas fixas (sem banco). Serviço de teste: dia 10/06, às 09:00. */
class AntiFuroRegrasTest {

    private static final LocalDate DIA = LocalDate.of(2026, 6, 10);

    private Agendamento servico() {
        return Agendamento.builder()
            .data(DIA)
            .horaInicio(LocalTime.of(9, 0))
            .horaFim(LocalTime.of(10, 0))
            .status(Agendamento.Status.CONFIRMADO)
            .build();
    }

    @Test
    void lembreteAbreAs18DaVespera() {
        assertEquals(LocalDateTime.of(2026, 6, 9, 18, 0), AntiFuroRegras.abreLembrete(servico()));
    }

    @Test
    void limiteDeConfirmacaoSao21DaVespera() {
        Agendamento a = servico();
        a.setLembreteEnviadoEm(LocalDateTime.of(2026, 6, 9, 18, 10));
        assertEquals(LocalDateTime.of(2026, 6, 9, 21, 0), AntiFuroRegras.limiteConfirmacao(a));
    }

    @Test
    void marcadoTardeEsperaDuasHorasDepoisDoLembreteAntesDeCobrar() {
        Agendamento a = servico();
        a.setLembreteEnviadoEm(LocalDateTime.of(2026, 6, 9, 20, 40));
        assertEquals(LocalDateTime.of(2026, 6, 9, 22, 40), AntiFuroRegras.limiteConfirmacao(a));
    }

    @Test
    void faltaSoLiberaTrintaMinutosDepoisDoHorario() {
        Agendamento a = servico();
        assertFalse(AntiFuroRegras.faltaLiberada(a, LocalDateTime.of(2026, 6, 10, 9, 29)));
        assertTrue(AntiFuroRegras.faltaLiberada(a, LocalDateTime.of(2026, 6, 10, 9, 30)));
    }

    @Test
    void atrasoAvisadoComPrevisaoNaoEhFalta() {
        Agendamento a = servico();
        // avisou às 09:10 que chega em 60 min (10:10): só vira falta depois de 10:40
        a.setAvisoCaminhoEm(LocalDateTime.of(2026, 6, 10, 9, 10));
        a.setPrevisaoChegadaMin(60);
        assertEquals(LocalTime.of(10, 10), AntiFuroRegras.chegadaPrevista(a));
        assertFalse(AntiFuroRegras.faltaLiberada(a, LocalDateTime.of(2026, 6, 10, 10, 39)));
        assertTrue(AntiFuroRegras.faltaLiberada(a, LocalDateTime.of(2026, 6, 10, 10, 40)));
    }

    @Test
    void previsaoAntesDoHorarioNaoAdiantaNada() {
        Agendamento a = servico();
        a.setAvisoCaminhoEm(LocalDateTime.of(2026, 6, 10, 7, 0));
        a.setPrevisaoChegadaMin(15);
        assertFalse(AntiFuroRegras.faltaLiberada(a, LocalDateTime.of(2026, 6, 10, 9, 29)));
        assertTrue(AntiFuroRegras.faltaLiberada(a, LocalDateTime.of(2026, 6, 10, 9, 30)));
    }

    @Test
    void servicoEncerradoOuJaRegistradoNaoLiberaFalta() {
        LocalDateTime tarde = LocalDateTime.of(2026, 6, 10, 12, 0);

        Agendamento concluido = servico();
        concluido.setStatus(Agendamento.Status.CONCLUIDO);
        assertFalse(AntiFuroRegras.faltaLiberada(concluido, tarde));

        Agendamento cancelado = servico();
        cancelado.setStatus(Agendamento.Status.CANCELADO);
        assertFalse(AntiFuroRegras.faltaLiberada(cancelado, tarde));

        Agendamento jaRegistrado = servico();
        jaRegistrado.setClienteCompareceu(false);
        assertFalse(AntiFuroRegras.faltaLiberada(jaRegistrado, tarde));
    }

    @Test
    void semAvisoNaoHaChegadaPrevista() {
        assertNull(AntiFuroRegras.chegadaPrevista(servico()));
    }

    @Test
    void rotuloDoDia() {
        assertEquals("Hoje", AntiFuroRegras.rotuloDia(DIA, DIA));
        assertEquals("Amanhã", AntiFuroRegras.rotuloDia(DIA, DIA.minusDays(1)));
        assertEquals("10/06", AntiFuroRegras.rotuloDia(DIA, DIA.minusDays(5)));
    }
}
