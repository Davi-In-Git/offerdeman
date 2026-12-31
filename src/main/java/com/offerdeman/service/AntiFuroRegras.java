package com.offerdeman.service;

import com.offerdeman.model.Agendamento;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * Regras de horário do "Anti-furo", sem banco nem Spring, para poderem ser testadas com datas fixas.
 *
 * Linha do tempo de um serviço marcado para o dia D:
 *   D-1 às 18 h  -> os dois recebem o lembrete ("Confirmo" / "Preciso remarcar")
 *   D-1 às 21 h  -> se o profissional não confirmou, o cliente é avisado (nunca antes de 2 h depois do lembrete)
 *   hora - 1 h   -> o profissional recebe "Hora de sair" (só serviço confirmado)
 *   dia D        -> o profissional toca em "Estou a caminho" (15, 30, 45 ou 60 min)
 *   hora + 30min -> quem foi plantado pode registrar que a outra parte não compareceu
 */
public final class AntiFuroRegras {

    // Brasília: o servidor pode rodar em outro fuso, mas "18 h da véspera" é horário de Brasília
    public static final ZoneId ZONA = ZoneId.of("America/Sao_Paulo");

    public static final LocalTime HORA_LEMBRETE = LocalTime.of(18, 0);
    public static final LocalTime HORA_LIMITE_CONFIRMACAO = LocalTime.of(21, 0);
    public static final int HORAS_MINIMAS_ENTRE_LEMBRETE_E_ALERTA = 2;
    public static final int TOLERANCIA_FALTA_MINUTOS = 30;
    public static final int MINUTOS_AVISO_SAIR = 60;
    public static final List<Integer> PREVISOES_VALIDAS = List.of(15, 30, 45, 60);

    private static final DateTimeFormatter DIA_MES = DateTimeFormatter.ofPattern("dd/MM");
    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("HH:mm");

    private AntiFuroRegras() {
    }

    public static LocalDateTime agora() {
        return LocalDateTime.now(ZONA);
    }

    public static boolean estaAtivo(Agendamento a) {
        return a.getStatus() == Agendamento.Status.PENDENTE || a.getStatus() == Agendamento.Status.CONFIRMADO;
    }

    public static LocalDateTime inicio(Agendamento a) {
        return LocalDateTime.of(a.getData(), a.getHoraInicio());
    }

    /** A partir de quando o lembrete deve ser enviado: 18 h da véspera. */
    public static LocalDateTime abreLembrete(Agendamento a) {
        return a.getData().minusDays(1).atTime(HORA_LEMBRETE);
    }

    /**
     * Até quando o profissional pode confirmar antes de o cliente ser avisado: 21 h da véspera.
     * Se o serviço foi marcado tarde (lembrete saiu depois das 19 h), espera 2 h para não cobrar de imediato.
     */
    public static LocalDateTime limiteConfirmacao(Agendamento a) {
        LocalDateTime limite = a.getData().minusDays(1).atTime(HORA_LIMITE_CONFIRMACAO);
        if (a.getLembreteEnviadoEm() != null) {
            LocalDateTime minimo = a.getLembreteEnviadoEm().plusHours(HORAS_MINIMAS_ENTRE_LEMBRETE_E_ALERTA);
            if (minimo.isAfter(limite)) return minimo;
        }
        return limite;
    }

    /**
     * Está na hora de lembrar o profissional de sair? De 1 h antes até o começo do serviço, uma vez só.
     * Só para serviço CONFIRMADO, e não para quem já avisou "Estou a caminho".
     */
    public static boolean horaDeSair(Agendamento a, LocalDateTime agora) {
        return a.getStatus() == Agendamento.Status.CONFIRMADO
            && a.getAvisoSairEm() == null && a.getAvisoCaminhoEm() == null
            && !agora.isBefore(inicio(a).minusMinutes(MINUTOS_AVISO_SAIR)) && agora.isBefore(inicio(a));
    }

    /** Horário estimado de chegada informado em "Estou a caminho", ou null se ainda não avisou. */
    public static LocalTime chegadaPrevista(Agendamento a) {
        if (a.getAvisoCaminhoEm() == null || a.getPrevisaoChegadaMin() == null) return null;
        return a.getAvisoCaminhoEm().plusMinutes(a.getPrevisaoChegadaMin()).toLocalTime();
    }

    /**
     * Já dá para registrar que a outra parte não compareceu? Só depois do horário marcado mais 30 minutos.
     * Se o profissional avisou que estava a caminho, vale a previsão dele: atraso por chuva ou trânsito com
     * aviso não é falta.
     * Só vale para agendamento CONFIRMADO: enquanto o profissional não aceitou, não há compromisso a cobrar.
     */
    public static boolean faltaLiberada(Agendamento a, LocalDateTime agora) {
        if (a.getStatus() != Agendamento.Status.CONFIRMADO || a.getPrestadorCompareceu() != null || a.getClienteCompareceu() != null) return false;
        LocalDateTime referencia = inicio(a);
        if (a.getAvisoCaminhoEm() != null && a.getPrevisaoChegadaMin() != null) {
            LocalDateTime previsto = a.getAvisoCaminhoEm().plusMinutes(a.getPrevisaoChegadaMin());
            if (previsto.isAfter(referencia)) referencia = previsto;
        }
        return !agora.isBefore(referencia.plusMinutes(TOLERANCIA_FALTA_MINUTOS));
    }

    /** "Hoje", "Amanhã" ou "12/05". */
    public static String rotuloDia(LocalDate data, LocalDate hoje) {
        if (data.equals(hoje)) return "Hoje";
        if (data.equals(hoje.plusDays(1))) return "Amanhã";
        return data.format(DIA_MES);
    }

    public static String formatarHora(LocalTime hora) {
        return hora.format(HORA);
    }

    public static String formatarDiaHora(LocalDate data, LocalTime hora) {
        return data.format(DateTimeFormatter.ofPattern("dd/MM/yyyy")) + " às " + hora.format(HORA);
    }
}
