package com.offerdeman.model;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Relatório ou chamado enviado ao Suporte (por ajuda.html, conta-suspensa.html ou aberto pelo próprio admin
 * para conversar diretamente com um cliente/prestador). Chega na aba Denúncias & Suporte do Painel Master
 * e permite troca de mensagens em chat diretamente com o usuário.
 */
@Entity
@Table(name = "chamados_suporte")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ChamadoSuporte extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "usuario_id")
    private User usuario;

    @Column(nullable = false, length = 150)
    private String nomeSolicitante;

    @Column(nullable = false, length = 120)
    private String emailSolicitante;

    @Column(nullable = false, length = 50)
    private Tipo tipo;

    @Column(nullable = false, length = 1500)
    private String descricao;

    @Column(nullable = false, length = 30)
    private Status status;

    private LocalDateTime ultimaAtualizacao;

    @Column(length = 150)
    private String resolvidoPor;

    private LocalDateTime resolvidoEm;

    @Getter
    public enum Tipo {
        PROFISSIONAL_NAO_COMPARECEU("Profissional não compareceu"),
        SERVICO_NAO_ENTREGUE("Serviço não entregue"),
        COMPORTAMENTO_INADEQUADO("Comportamento inadequado"),
        COBRANCA_INDEVIDA("Cobrança indevida"),
        CONTESTACAO_SUSPENSAO("Contestação de suspensão"),
        ATENDIMENTO_DENUNCIA("Retorno de denúncia / moderação"),
        EXCLUSAO_CONTA("Exclusão ou dados da conta"),
        ERRO_TECNICO("Erro técnico no site"),
        OUTRO("Outro");

        private final String label;

        Tipo(String label) {
            this.label = label;
        }
    }

    @Getter
    public enum Status {
        ABERTO("Aberto"),
        EM_ATENDIMENTO("Em atendimento"),
        RESPONDIDO("Respondido"),
        RESOLVIDO("Resolvido"),
        DESCARTADO("Descartado");

        private final String label;

        Status(String label) {
            this.label = label;
        }
    }
}
