package com.offerdeman.service;

import com.offerdeman.exception.BusinessException;
import com.offerdeman.exception.ContaSuspensaException;
import com.offerdeman.model.User;
import lombok.Getter;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Regras puras de suspensão temporária de contas:
 * durações válidas são estritamente 2 dias, 1 semana, 1 mês e no máximo 6 meses (180 dias).
 */
public final class SuspensaoRegras {

    public static final int MAXIMO_DIAS = 180;
    private static final DateTimeFormatter DATA_HORA = DateTimeFormatter.ofPattern("dd/MM/yyyy 'às' HH:mm");

    private SuspensaoRegras() {}

    @Getter
    public enum Duracao {
        DOIS_DIAS(2, "2 dias"),
        UMA_SEMANA(7, "1 semana"),
        UM_MES(30, "1 mês"),
        SEIS_MESES(180, "6 meses");

        private final int dias;
        private final String label;

        Duracao(int dias, String label) {
            this.dias = dias;
            this.label = label;
        }

        public static Duracao deCodigo(String codigo) {
            if (codigo == null || codigo.isBlank()) {
                throw new BusinessException("Escolha a duração da suspensão (2 dias, 1 semana, 1 mês ou 6 meses)");
            }
            String norm = codigo.trim().toUpperCase();
            return switch (norm) {
                case "DOIS_DIAS", "2_DIAS", "2DIAS", "2" -> DOIS_DIAS;
                case "UMA_SEMANA", "7_DIAS", "7DIAS", "7" -> UMA_SEMANA;
                case "UM_MES", "30_DIAS", "30DIAS", "30" -> UM_MES;
                case "SEIS_MESES", "180_DIAS", "180DIAS", "180" -> SEIS_MESES;
                default -> throw new BusinessException("Duração inválida. Use apenas: 2 dias, 1 semana, 1 mês ou no máximo 6 meses.");
            };
        }
    }

    public static LocalDateTime calcularTermino(LocalDateTime agora, Duracao duracao) {
        return agora.plusDays(duracao.getDias());
    }

    public static String formatarLiberacao(LocalDateTime ate) {
        return ate == null ? "" : ate.format(DATA_HORA);
    }

    public static String formatarTempoRestante(LocalDateTime agora, LocalDateTime ate) {
        if (ate == null || !ate.isAfter(agora)) return "liberada";
        Duration d = Duration.between(agora, ate);
        long dias = d.toDays();
        long horas = d.toHoursPart();
        long minutos = d.toMinutesPart();

        if (dias > 0) {
            String dTxt = dias == 1 ? "1 dia" : dias + " dias";
            if (horas > 0) {
                return dTxt + " e " + (horas == 1 ? "1 hora" : horas + " horas");
            }
            return dTxt;
        }
        if (horas > 0) {
            String hTxt = horas == 1 ? "1 hora" : horas + " horas";
            if (minutos > 0) {
                return hTxt + " e " + (minutos == 1 ? "1 minuto" : minutos + " minutos");
            }
            return hTxt;
        }
        if (minutos > 0) {
            return minutos == 1 ? "1 minuto" : minutos + " minutos";
        }
        return "menos de 1 minuto";
    }

    public static ContaSuspensaException criarExcecao(User user, LocalDateTime agora) {
        LocalDateTime ate = user.getSuspensoAte();
        String ateFmt = formatarLiberacao(ate);
        String restante = formatarTempoRestante(agora, ate);
        String motivo = (user.getMotivoSuspensao() == null || user.getMotivoSuspensao().isBlank())
            ? "Violação das regras de convivência e segurança da plataforma."
            : user.getMotivoSuspensao();

        String msg = "Sua conta foi suspensa da plataforma. Liberação prevista em " + ateFmt
            + " (faltam " + restante + ").";
        return new ContaSuspensaException(msg, ate, ateFmt, restante, motivo);
    }

    public static Map<String, Object> corpoRespostaHttp(User user, LocalDateTime agora) {
        ContaSuspensaException ex = criarExcecao(user, agora);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("timestamp", agora.toString());
        body.put("status", 403);
        body.put("codigo", ContaSuspensaException.CODIGO);
        body.put("message", ex.getMessage());
        body.put("motivo", ex.getMotivo());
        body.put("suspensoAte", ex.getSuspensoAte() != null ? ex.getSuspensoAte().toString() : null);
        body.put("suspensoAteFormatado", ex.getSuspensoAteFormatado());
        body.put("tempoRestante", ex.getTempoRestante());
        body.put("suporteEmail", ContaSuspensaException.SUPORTE_EMAIL);
        return body;
    }
}
