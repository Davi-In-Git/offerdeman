package com.offerdeman.service;

import com.offerdeman.model.Message;
import com.offerdeman.model.User;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/** Regras da metodologia justa e fidedigna de avaliação de tempo de resposta. */
class RespostaServiceTest {

    private static final LocalDateTime AGORA = LocalDateTime.of(2026, 6, 15, 16, 0);
    private final User prestador = User.builder().id(UUID.randomUUID()).name("Prof").build();
    private final User cliente1 = User.builder().id(UUID.randomUUID()).name("Cliente 1").build();
    private final User cliente2 = User.builder().id(UUID.randomUUID()).name("Cliente 2").build();

    private Message msg(User sender, LocalDateTime ts) {
        return Message.builder().sender(sender).content("oi").timestamp(ts).build();
    }

    @Test
    void madrugadaNaoPenalizaHorarioComercialJusto() {
        // Cliente manda às 23:00 e profissional responde às 08:12 -> apenas 12 min úteis
        assertEquals(12, RespostaService.minutosJustosEntre(
            LocalDateTime.of(2026, 6, 14, 23, 0),
            LocalDateTime.of(2026, 6, 15, 8, 12)));

        // Cruza fim de expediente (19:50 -> 20:00 = 10 min) + manhã seguinte (08:00 -> 08:10 = 10 min) = 20 min
        assertEquals(20, RespostaService.minutosJustosEntre(
            LocalDateTime.of(2026, 6, 14, 19, 50),
            LocalDateTime.of(2026, 6, 15, 8, 10)));

        // Respondeu rápido fora do expediente (22:00 -> 22:08) -> conta 8 min reais (não 0 artificial)
        assertEquals(8, RespostaService.minutosJustosEntre(
            LocalDateTime.of(2026, 6, 14, 22, 0),
            LocalDateTime.of(2026, 6, 14, 22, 8)));
    }

    @Test
    void rajadaDoClienteContaAPrimeiraMensagemSemResposta() {
        List<Message> conv = List.of(
            msg(cliente1, LocalDateTime.of(2026, 6, 15, 10, 0)),
            msg(cliente1, LocalDateTime.of(2026, 6, 15, 10, 5)),
            msg(cliente1, LocalDateTime.of(2026, 6, 15, 10, 15)),
            msg(prestador, LocalDateTime.of(2026, 6, 15, 10, 20)),
            msg(cliente1, LocalDateTime.of(2026, 6, 15, 11, 0)),
            msg(prestador, LocalDateTime.of(2026, 6, 15, 11, 10))
        );
        RespostaService.MetricasResposta m = RespostaService.calcularDeConversas(List.of(conv), prestador.getId(), AGORA);
        // Turno 1 = 20 min (desde 10:00), Turno 2 = 10 min -> mediana = 15 min
        assertEquals(15, m.tempoMedianoMinutos());
        assertEquals(100, m.taxaRespostaPercentual());
        assertEquals(2, m.totalRespostasAvaliadas());
        assertEquals("MUITO_RAPIDO", m.nivelResposta());
    }

    @Test
    void medianaProtegeContraUmUnicoAtrasoIsolado() {
        List<Message> conv = List.of(
            msg(cliente1, LocalDateTime.of(2026, 6, 10, 9, 0)),  msg(prestador, LocalDateTime.of(2026, 6, 10, 9, 5)),
            msg(cliente1, LocalDateTime.of(2026, 6, 11, 9, 0)),  msg(prestador, LocalDateTime.of(2026, 6, 11, 9, 8)),
            msg(cliente1, LocalDateTime.of(2026, 6, 12, 9, 0)),  msg(prestador, LocalDateTime.of(2026, 6, 12, 9, 10)),
            msg(cliente1, LocalDateTime.of(2026, 6, 13, 9, 0)),  msg(prestador, LocalDateTime.of(2026, 6, 13, 9, 12)),
            msg(cliente1, LocalDateTime.of(2026, 6, 14, 9, 0)),  msg(prestador, LocalDateTime.of(2026, 6, 15, 15, 0))
        );
        RespostaService.MetricasResposta m = RespostaService.calcularDeConversas(List.of(conv), prestador.getId(), AGORA);
        assertEquals(10, m.tempoMedianoMinutos());
        assertEquals("MUITO_RAPIDO", m.nivelResposta());
    }

    @Test
    void ignorarClientesImpedeSeloDeRespostaRapida() {
        List<List<Message>> conversas = List.of(
            List.of(msg(cliente1, LocalDateTime.of(2026, 6, 15, 10, 0)), msg(prestador, LocalDateTime.of(2026, 6, 15, 10, 2)),
                    msg(cliente1, LocalDateTime.of(2026, 6, 15, 10, 5)), msg(prestador, LocalDateTime.of(2026, 6, 15, 10, 7))),
            List.of(msg(cliente2, LocalDateTime.of(2026, 6, 14, 10, 0))),
            List.of(msg(cliente2, LocalDateTime.of(2026, 6, 13, 10, 0))),
            List.of(msg(cliente2, LocalDateTime.of(2026, 6, 12, 10, 0))),
            List.of(msg(cliente2, LocalDateTime.of(2026, 6, 11, 10, 0)))
        );
        RespostaService.MetricasResposta m = RespostaService.calcularDeConversas(conversas, prestador.getId(), AGORA);
        // 2 respondidos de 6 turnos = 33% -> LENTO mesmo com mediana de 2 min
        assertEquals(2, m.tempoMedianoMinutos());
        assertEquals(33, m.taxaRespostaPercentual());
        assertEquals("LENTO", m.nivelResposta());
    }

    @Test
    void amostraMinimaExigePeloMenosDuasRespostasParaSeloRapido() {
        List<Message> conv = List.of(
            msg(cliente1, LocalDateTime.of(2026, 6, 15, 10, 0)),
            msg(prestador, LocalDateTime.of(2026, 6, 15, 10, 3))
        );
        RespostaService.MetricasResposta m = RespostaService.calcularDeConversas(List.of(conv), prestador.getId(), AGORA);
        assertEquals(3, m.tempoMedianoMinutos());
        assertEquals(1, m.totalRespostasAvaliadas());
        assertEquals("MODERADO", m.nivelResposta(), "1 resposta isolada não deve dar selo rápido prematuro");
    }

    @Test
    void ignoraHistoricoAntigoEMensagensRecentesAindaEmAberto() {
        List<List<Message>> conversas = List.of(
            // Mais de 90 dias atrás: não entra
            List.of(msg(cliente1, AGORA.minusDays(120)), msg(prestador, AGORA.minusDays(119))),
            // 2 respostas recentes boas
            List.of(
                msg(cliente1, LocalDateTime.of(2026, 6, 15, 9, 0)), msg(prestador, LocalDateTime.of(2026, 6, 15, 9, 10)),
                msg(cliente1, LocalDateTime.of(2026, 6, 15, 10, 0)), msg(prestador, LocalDateTime.of(2026, 6, 15, 10, 12))
            ),
            // Cliente acabou de mandar há 30 min (< 2h): ainda não penaliza a taxa
            List.of(msg(cliente2, AGORA.minusMinutes(30)))
        );
        RespostaService.MetricasResposta m = RespostaService.calcularDeConversas(conversas, prestador.getId(), AGORA);
        assertEquals(11, m.tempoMedianoMinutos());
        assertEquals(100, m.taxaRespostaPercentual());
        assertEquals(2, m.totalRespostasAvaliadas());
        assertEquals("MUITO_RAPIDO", m.nivelResposta());
    }
}
