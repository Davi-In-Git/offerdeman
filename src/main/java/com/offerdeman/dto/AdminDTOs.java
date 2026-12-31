package com.offerdeman.dto;

import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** DTOs de resposta do Painel Master do Administrador. */
public final class AdminDTOs {

    private AdminDTOs() {}

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
    public static class ContagemItem {
        private String label;
        private long quantidade;
    }

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
    public static class ResumoDTO {
        private String saudacao;
        private String adminNome;
        private String adminEmail;
        private String ipAtual;
        private String mesReferenciaLabel;

        private long totalUsuarios;
        private long totalClientes;
        private long totalPrestadores;
        private long totalAdmins;
        private long usuariosAtivos;
        private long usuariosInativos;
        private long prestadoresAtendendo;
        private long prestadoresVerificados;
        private long cadastrosIncompletos;
        private Map<String, Long> niveisPrestadores;

        private long totalAgendamentos;
        private long agendamentosPendentes;
        private long agendamentosConfirmados;
        private long agendamentosConcluidos;
        private long agendamentosCancelados;
        private long faltasPrestadores;
        private long faltasClientes;

        private long totalPedidos;
        private long pedidosAbertos;
        private long pedidosEmAndamento;
        private long pedidosConcluidos;
        private long pedidosCancelados;
        private long totalPropostas;

        private BigDecimal movimentacaoMes;
        private BigDecimal movimentacaoTotal;

        private long totalAvaliacoes;
        private double mediaGeralAvaliacoes;
        private long totalConversas;
        private long totalMensagens;
        private long alertasChatDisparados;
        private long totalLogsAuditoria;
        private long denunciasAbertas;
        private long chamadosSuporteAbertos;
        private long usuariosSuspensos;

        private List<ContagemItem> topServicos;
        private List<ContagemItem> topRegioes;
    }

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
    public static class UserItemDTO {
        private UUID id;
        private String name;
        private String email;
        private String role;
        private String roleLabel;
        private boolean active;
        private String regiao;
        private String regiaoLabel;
        private String cep;
        private boolean cadastroCompleto;
        private List<String> pendencias;
        private LocalDateTime createdAt;

        // Suspensão temporária (máx. 6 meses)
        private boolean suspenso;
        private LocalDateTime suspensoAte;
        private String suspensoAteFormatado;
        private String tempoRestanteSuspensao;
        private String motivoSuspensao;

        // Dados de prestador (quando role == PRESTADOR)
        private UUID prestadorId;
        private String categoria;
        private String categoriaLabel;
        private boolean verificado;
        private boolean prestadorAtivo;
        private String nivel;
        private String nivelLabel;
        private String nivelIcone;
        private Double mediaAvaliacoes;
        private Integer totalAvaliacoes;
        private Integer servicosConcluidos;
        private BigDecimal movimentacaoTotal;
    }

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
    public static class ConversaItemDTO {
        private UUID id;
        private UUID clienteId;
        private String clienteNome;
        private String clienteEmail;
        private UUID prestadorId;
        private String prestadorNome;
        private String prestadorEmail;
        private String categoriaLabel;
        private long totalMensagens;
        private long alertasSeguranca;
        private String ultimaMensagem;
        private LocalDateTime ultimaAtualizacao;
    }

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
    public static class AuditLogDTO {
        private UUID id;
        private UUID adminId;
        private String adminEmail;
        private String adminNome;
        private String acao;
        private String entidadeAlvo;
        private String alvoId;
        private String detalhes;
        private String ipAddress;
        private String userAgent;
        private LocalDateTime createdAt;
    }

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
    public static class OperacoesDTO {
        private List<AgendamentoAdminItem> agendamentos;
        private List<PedidoAdminItem> pedidos;
        private List<ReviewAdminItem> avaliacoes;
    }

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
    public static class AgendamentoAdminItem {
        private UUID id;
        private LocalDate data;
        private String horaInicio;
        private String clienteNome;
        private String prestadorNome;
        private String categoriaLabel;
        private String status;
        private BigDecimal valorCombinado;
    }

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
    public static class PedidoAdminItem {
        private UUID id;
        private String clienteNome;
        private String prestadorNome;
        private String categoriaLabel;
        private String regiaoLabel;
        private String descricao;
        private String status;
        private BigDecimal valor;
        private LocalDateTime createdAt;
    }

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
    public static class ReviewAdminItem {
        private UUID id;
        private String clienteNome;
        private String prestadorNome;
        private int rating;
        private String comment;
        private boolean verificada;
        private LocalDateTime createdAt;
    }

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
    public static class DenunciaItemDTO {
        private UUID id;
        private UUID conversationId;
        private UUID denuncianteId;
        private String denuncianteNome;
        private String denuncianteEmail;
        private UUID denunciadoId;
        private String denunciadoNome;
        private String denunciadoEmail;
        private String motivo;
        private String motivoLabel;
        private String descricao;
        private String status;
        private String statusLabel;
        private String observacaoAdmin;
        private String resolvidaPor;
        private LocalDateTime resolvidaEm;
        private LocalDateTime createdAt;
    }
}
