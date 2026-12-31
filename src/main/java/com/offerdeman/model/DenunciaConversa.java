package com.offerdeman.model;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Denúncia de conversa feita por um dos participantes do chat (cliente ou prestador)
 * com motivo estruturado + explicação obrigatória, encaminhada ao Painel Master do Administrador.
 */
@Entity
@Table(name = "denuncias_conversa")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DenunciaConversa extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    // Pode ficar nulo caso o admin exclua a conversa posteriormente (preserva o histórico da denúncia)
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "conversation_id")
    private Conversation conversation;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "denunciante_id")
    private User denunciante;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "denunciado_id")
    private User denunciado;

    @Column(nullable = false, length = 150)
    private String denuncianteNome;

    @Column(nullable = false, length = 120)
    private String denuncianteEmail;

    @Column(nullable = false, length = 150)
    private String denunciadoNome;

    @Column(nullable = false, length = 120)
    private String denunciadoEmail;

    @Column(nullable = false, length = 40)
    private Motivo motivo;

    @Column(nullable = false, length = 1000)
    private String descricao;

    @Column(nullable = false, length = 30)
    private Status status;

    @Column(length = 1000)
    private String observacaoAdmin;

    @Column(length = 150)
    private String resolvidaPor;

    private LocalDateTime resolvidaEm;

    @Getter
    public enum Motivo {
        GOLPE_OU_FRAUDE("Tentativa de golpe ou fraude"),
        COBRANCA_INDEVIDA("Cobrança indevida / Pix adiantado"),
        ASSEDIO_OU_OFENSA("Assédio, ameaça ou ofensa"),
        CONTEUDO_IMPROPRIO("Conteúdo impróprio ou spam"),
        PERFIL_FALSO("Perfil falso ou falsidade"),
        OUTRO("Outro motivo");

        private final String label;

        Motivo(String label) {
            this.label = label;
        }
    }

    @Getter
    public enum Status {
        ABERTA("Aberta"),
        EM_ANALISE("Em análise"),
        RESOLVIDA("Resolvida"),
        DESCARTADA("Descartada");

        private final String label;

        Status(String label) {
            this.label = label;
        }
    }
}
