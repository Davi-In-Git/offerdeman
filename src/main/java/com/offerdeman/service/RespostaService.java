package com.offerdeman.service;

import com.offerdeman.model.Conversation;
import com.offerdeman.model.Message;
import com.offerdeman.model.Prestador;
import com.offerdeman.repository.ConversationRepository;
import com.offerdeman.repository.MessageRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

/**
 * Avaliação justa e fidedigna do tempo de resposta do prestador.
 *
 * <p>Metodologia:
 * <ul>
 *   <li><b>Janela recente:</b> considera mensagens dos últimos {@value #JANELA_DIAS} dias.</li>
 *   <li><b>Primeiro contato do turno:</b> quando o cliente envia várias mensagens seguidas, o relógio começa
 *       na primeira mensagem sem resposta (evita distorção por rajada de mensagens).</li>
 *   <li><b>Horário comercial justo (08:00–20:00, Brasília):</b> mensagens enviadas de madrugada não penalizam
 *       o prestador enquanto ele dorme; se ele responder dentro da própria madrugada/noite, conta o tempo real.</li>
 *   <li><b>Mediana (não média simples):</b> um atraso isolado não derruba quem responde bem de forma consistente.</li>
 *   <li><b>Taxa de resposta real:</b> turnos sem resposta abertos há mais de {@value #TOLERANCIA_SEM_RESPOSTA_HORAS} h
 *       entram no denominador, impedindo que ignorar clientes e responder só 1 rápido dê selo falso.</li>
 *   <li><b>Amostra mínima:</b> o selo "Responde rápido" exige pelo menos {@value #MINIMO_RESPOSTAS_PARA_SELO} respostas
 *       e taxa de resposta mínima (80% para muito rápido / 75% para rápido).</li>
 * </ul>
 */
@Service
@RequiredArgsConstructor
public class RespostaService {

    public static final int JANELA_DIAS = 90;
    public static final LocalTime INICIO_EXPEDIENTE = LocalTime.of(8, 0);
    public static final LocalTime FIM_EXPEDIENTE = LocalTime.of(20, 0);
    public static final int TOLERANCIA_SEM_RESPOSTA_HORAS = 2;
    public static final int MINIMO_RESPOSTAS_PARA_SELO = 2;
    public static final long TETO_MINUTOS_POR_TURNO = 48L * 60L;

    public static final int LIMITE_MUITO_RAPIDO_MIN = 30;
    public static final int LIMITE_RAPIDO_MIN = 60;
    public static final int LIMITE_MODERADO_MIN = 240;
    public static final int TAXA_MINIMA_MUITO_RAPIDO = 80;
    public static final int TAXA_MINIMA_RAPIDO = 75;

    private final ConversationRepository conversationRepository;
    private final MessageRepository messageRepository;

    public record MetricasResposta(
        Integer tempoMedianoMinutos,
        Integer taxaRespostaPercentual,
        int totalRespostasAvaliadas,
        String nivelResposta
    ) {
        public static MetricasResposta vazia() {
            return new MetricasResposta(null, null, 0, null);
        }
    }

    @Transactional(readOnly = true)
    public Integer calcularTempoMedioMinutos(Prestador prestador) {
        return calcularMetricas(prestador).tempoMedianoMinutos();
    }

    @Transactional(readOnly = true)
    public MetricasResposta calcularMetricas(Prestador prestador) {
        return calcularMetricas(prestador, AntiFuroRegras.agora());
    }

    @Transactional(readOnly = true)
    public MetricasResposta calcularMetricas(Prestador prestador, LocalDateTime agora) {
        List<Conversation> conversas = conversationRepository.findByPrestador(prestador);
        UUID prestadorUserId = prestador.getUsuario().getId();
        List<List<Message>> mensagensPorConversa = new ArrayList<>();
        for (Conversation c : conversas) {
            if (c.getCliente().getId().equals(prestadorUserId)) continue; // ignora auto-conversa
            mensagensPorConversa.add(messageRepository.findByConversationOrderByTimestampAsc(c));
        }
        return calcularDeConversas(mensagensPorConversa, prestadorUserId, agora);
    }

    /** Função pura (testável sem banco) que aplica toda a metodologia justa sobre as mensagens. */
    public static MetricasResposta calcularDeConversas(List<List<Message>> conversas,
                                                       UUID prestadorUserId,
                                                       LocalDateTime agora) {
        LocalDateTime corte = agora.minusDays(JANELA_DIAS);
        LocalDateTime limiteSemResposta = agora.minusHours(TOLERANCIA_SEM_RESPOSTA_HORAS);

        List<Long> temposUteis = new ArrayList<>();
        int turnosRespondidos = 0;
        int turnosSemResposta = 0;

        for (List<Message> mensagens : conversas) {
            LocalDateTime inicioTurnoCliente = null;
            for (Message m : mensagens) {
                if (m.getTimestamp() == null) continue;
                boolean ehPrestador = m.getSender() != null && prestadorUserId.equals(m.getSender().getId());
                if (!ehPrestador) {
                    // Marca apenas a PRIMEIRA mensagem não respondida do turno do cliente
                    if (inicioTurnoCliente == null) {
                        inicioTurnoCliente = m.getTimestamp();
                    }
                } else if (inicioTurnoCliente != null) {
                    if (!m.getTimestamp().isBefore(corte) && !m.getTimestamp().isBefore(inicioTurnoCliente)) {
                        long minutos = Math.min(TETO_MINUTOS_POR_TURNO,
                            minutosJustosEntre(inicioTurnoCliente, m.getTimestamp()));
                        temposUteis.add(minutos);
                        turnosRespondidos++;
                    }
                    inicioTurnoCliente = null;
                }
            }
            // Se o cliente ficou esperando sem resposta há mais de 2h dentro da janela recente, conta na taxa
            if (inicioTurnoCliente != null
                    && !inicioTurnoCliente.isBefore(corte)
                    && !inicioTurnoCliente.isAfter(limiteSemResposta)) {
                turnosSemResposta++;
            }
        }

        int totalTurnos = turnosRespondidos + turnosSemResposta;
        if (totalTurnos == 0) {
            return MetricasResposta.vazia();
        }

        int taxa = (int) Math.round((turnosRespondidos * 100.0) / totalTurnos);
        Integer mediana = temposUteis.isEmpty() ? null : calcularMediana(temposUteis);
        String nivel = classificarNivel(mediana, taxa, turnosRespondidos);
        return new MetricasResposta(mediana, taxa, turnosRespondidos, nivel);
    }

    /**
     * Conta apenas minutos em horário comercial (08:00–20:00). Se a mensagem e a resposta ocorreram ambas fora
     * do expediente na mesma noite/madrugada (sem atravessar o expediente), retorna o tempo real decorrido.
     */
    public static long minutosJustosEntre(LocalDateTime inicio, LocalDateTime fim) {
        if (inicio == null || fim == null || !fim.isAfter(inicio)) return 0;

        long minutosReais = ChronoUnit.MINUTES.between(inicio, fim);
        long minutosComerciais = 0;

        LocalDate dia = inicio.toLocalDate();
        LocalDate ultimoDia = fim.toLocalDate();
        while (!dia.isAfter(ultimoDia)) {
            LocalDateTime abre = LocalDateTime.of(dia, INICIO_EXPEDIENTE);
            LocalDateTime fecha = LocalDateTime.of(dia, FIM_EXPEDIENTE);
            LocalDateTime de = inicio.isAfter(abre) ? inicio : abre;
            LocalDateTime ate = fim.isBefore(fecha) ? fim : fecha;
            if (ate.isAfter(de)) {
                minutosComerciais += ChronoUnit.MINUTES.between(de, ate);
            }
            dia = dia.plusDays(1);
        }

        // Respondeu rápido fora do horário comercial (ex.: 22:00 -> 22:08): usa o tempo real, não 0 min artificial
        if (minutosComerciais == 0) {
            return Math.min(minutosReais, 60);
        }
        return minutosComerciais;
    }

    private static int calcularMediana(List<Long> valores) {
        List<Long> ordenados = new ArrayList<>(valores);
        Collections.sort(ordenados);
        int n = ordenados.size();
        if (n % 2 == 1) {
            return ordenados.get(n / 2).intValue();
        }
        return (int) Math.round((ordenados.get(n / 2 - 1) + ordenados.get(n / 2)) / 2.0);
    }

    public static String classificarNivel(Integer medianaMinutos, int taxaPercentual, int totalRespostas) {
        if (medianaMinutos == null || totalRespostas == 0) {
            return taxaPercentual < 50 ? "LENTO" : null;
        }
        if (totalRespostas >= MINIMO_RESPOSTAS_PARA_SELO
                && medianaMinutos <= LIMITE_MUITO_RAPIDO_MIN
                && taxaPercentual >= TAXA_MINIMA_MUITO_RAPIDO) {
            return "MUITO_RAPIDO";
        }
        if (totalRespostas >= MINIMO_RESPOSTAS_PARA_SELO
                && medianaMinutos <= LIMITE_RAPIDO_MIN
                && taxaPercentual >= TAXA_MINIMA_RAPIDO) {
            return "RAPIDO";
        }
        if (taxaPercentual < 50 || medianaMinutos > LIMITE_MODERADO_MIN) {
            return "LENTO";
        }
        return "MODERADO";
    }
}
