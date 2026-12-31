package com.offerdeman.dto;

import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PrestadorDashboardDTO {

    private String saudacao;
    private String nomePrestador;
    private String mesReferencia;      // yyyy-MM
    private String mesReferenciaLabel; // ex.: Dezembro/2026

    // Sistema de níveis (BRONZE -> PRATA -> OURO -> DIAMANTE exclusivo da plataforma com Verificado)
    private String nivel;
    private String nivelLabel;
    private String nivelIcone;
    private String proximoNivel;
    private int progressoPercentual;
    private List<String> requisitosFaltantes;
    private boolean verificado;

    // Métricas do mês selecionado (movimentações de serviços concluídos — não é saldo em conta)
    private int clientesAtendidosMes;
    private int servicosConcluidosMes;
    private BigDecimal movimentacaoMes;
    private int agendamentosPendentes;
    private int agendamentosConfirmados;

    // Métricas acumuladas reais
    private int servicosConcluidosTotal;
    private int clientesAtendidosTotal;
    private BigDecimal movimentacaoTotal;
    private double mediaAvaliacoes;
    private int totalAvaliacoes;
    private long servicosComparecidos;
    private long servicosRegistrados;
    private Integer taxaComparecimentoPercentual;

    // Tempo de resposta justo
    private Integer tempoMedioRespostaMinutos;
    private Integer taxaRespostaPercentual;
    private Integer totalRespostasAvaliadas;
    private String nivelResposta;

    // Movimentações reais de serviços concluídos no mês + avaliações permanentes (somente leitura)
    private List<MovimentacaoItemDTO> movimentacoesMes;
    private List<ReviewResponseDTO> avaliacoes;

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class MovimentacaoItemDTO {
        private UUID id;
        private String tipo; // AGENDAMENTO | PEDIDO
        private LocalDate data;
        private String clienteNome;
        private String descricao;
        private BigDecimal valor;
    }
}
