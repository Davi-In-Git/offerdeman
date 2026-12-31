package com.offerdeman.service;

import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Regras puras e antifraude dos níveis do prestador (Bronze, Prata, Ouro e Diamante).
 *
 * <ul>
 *   <li><b>BRONZE:</b> nível inicial na plataforma.</li>
 *   <li><b>PRATA:</b> &ge; 3 serviços concluídos + nota média &ge; 4,0 + comparecimento &ge; 80%.</li>
 *   <li><b>OURO:</b> &ge; 10 serviços concluídos + nota média &ge; 4,5 + comparecimento &ge; 90% + taxa de resposta &ge; 70% (se houver histórico).</li>
 *   <li><b>DIAMANTE:</b> concedido <b>exclusivamente pela própria plataforma</b> ao verificar o profissional ({@code verificado = true}).</li>
 * </ul>
 */
public final class PrestadorNivelRegras {

    public static final int MIN_SERVICOS_PRATA = 3;
    public static final double MIN_NOTA_PRATA = 4.0;
    public static final int MIN_COMPARECIMENTO_PRATA = 80;

    public static final int MIN_SERVICOS_OURO = 10;
    public static final double MIN_NOTA_OURO = 4.5;
    public static final int MIN_COMPARECIMENTO_OURO = 90;
    public static final int MIN_RESPOSTA_OURO = 70;

    private PrestadorNivelRegras() {}

    public record ResultadoNivel(
        String codigo,
        String label,
        String icone,
        String proximoNivel,
        int progressoPercentual,
        List<String> faltam
    ) {}

    public static String saudacaoPorHorario(LocalTime hora) {
        int h = hora.getHour();
        if (h >= 5 && h < 12) return "Bom dia";
        if (h >= 12 && h < 18) return "Boa tarde";
        return "Boa noite";
    }

    public static ResultadoNivel avaliar(boolean verificado,
                                         int servicosConcluidos,
                                         double mediaAvaliacoes,
                                         Integer taxaComparecimento,
                                         Integer taxaResposta) {
        // Diamante é exclusivo da plataforma: só quem recebeu o selo Verificado (✓) do admin
        if (verificado) {
            return new ResultadoNivel("DIAMANTE", "Diamante", "💎", null, 100,
                List.of("Nível máximo concedido pela plataforma junto ao selo Verificado ✓."));
        }

        boolean compPrataOk = taxaComparecimento == null || taxaComparecimento >= MIN_COMPARECIMENTO_PRATA;
        boolean compOuroOk = taxaComparecimento == null || taxaComparecimento >= MIN_COMPARECIMENTO_OURO;
        boolean respOuroOk = taxaResposta == null || taxaResposta >= MIN_RESPOSTA_OURO;

        boolean ehOuro = servicosConcluidos >= MIN_SERVICOS_OURO
            && mediaAvaliacoes >= MIN_NOTA_OURO
            && compOuroOk
            && respOuroOk;
        if (ehOuro) {
            return new ResultadoNivel("OURO", "Ouro", "🥇", "Diamante", 85,
                List.of("O nível Diamante é concedido pela própria plataforma OfferDeman junto ao selo Verificado ✓."));
        }

        boolean ehPrata = servicosConcluidos >= MIN_SERVICOS_PRATA
            && mediaAvaliacoes >= MIN_NOTA_PRATA
            && compPrataOk;
        if (ehPrata) {
            List<String> faltam = new ArrayList<>();
            if (servicosConcluidos < MIN_SERVICOS_OURO) {
                int r = MIN_SERVICOS_OURO - servicosConcluidos;
                faltam.add("Concluir mais " + r + (r == 1 ? " serviço" : " serviços") + " (" + servicosConcluidos + "/" + MIN_SERVICOS_OURO + ")");
            }
            if (mediaAvaliacoes < MIN_NOTA_OURO) {
                faltam.add("Atingir nota média 4,5+ (atual: " + String.format("%.1f", mediaAvaliacoes) + ")");
            }
            if (!compOuroOk) {
                faltam.add("Manter comparecimento em 90%+ (atual: " + taxaComparecimento + "%)");
            }
            if (!respOuroOk) {
                faltam.add("Manter taxa de resposta em 70%+ (atual: " + taxaResposta + "%)");
            }
            int pctServ = Math.min(100, (int) Math.round((servicosConcluidos * 100.0) / MIN_SERVICOS_OURO));
            return new ResultadoNivel("PRATA", "Prata", "🥈", "Ouro", Math.max(35, Math.min(95, pctServ)), faltam);
        }

        List<String> faltam = new ArrayList<>();
        if (servicosConcluidos < MIN_SERVICOS_PRATA) {
            int r = MIN_SERVICOS_PRATA - servicosConcluidos;
            faltam.add("Concluir mais " + r + (r == 1 ? " serviço" : " serviços") + " (" + servicosConcluidos + "/" + MIN_SERVICOS_PRATA + ")");
        }
        if (mediaAvaliacoes < MIN_NOTA_PRATA) {
            faltam.add("Ter nota média 4,0+ em avaliações (atual: " + String.format("%.1f", mediaAvaliacoes) + ")");
        }
        if (!compPrataOk) {
            faltam.add("Manter comparecimento em 80%+ (atual: " + taxaComparecimento + "%)");
        }
        int pct = Math.min(95, (int) Math.round((servicosConcluidos * 100.0) / MIN_SERVICOS_PRATA));
        return new ResultadoNivel("BRONZE", "Bronze", "🥉", "Prata", pct, faltam);
    }
}
