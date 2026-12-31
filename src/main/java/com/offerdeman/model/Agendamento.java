package com.offerdeman.model;

import lombok.*;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.UUID;

@Entity
@Table(name = "agendamento")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Agendamento extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "prestador_id", nullable = false)
    private Prestador prestador;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "cliente_id", nullable = false)
    private User cliente;

    @Column(nullable = false)
    private LocalDate data;

    @Column(nullable = false)
    private LocalTime horaInicio;

    @Column(nullable = false)
    private LocalTime horaFim;

    @Column(nullable = false)
    @Builder.Default
    private Status status = Status.PENDENTE;

    // ---- Anti-furo: lembrete da véspera, "estou a caminho" e registro de comparecimento ----

    // quando o site avisou os dois (18 h da véspera) e quando avisou o cliente que o profissional não confirmou (21 h)
    private LocalDateTime lembreteEnviadoEm;
    private LocalDateTime alertaSemConfirmacaoEm;
    // quando o site avisou o profissional de que está na hora de sair (1 h antes do serviço confirmado)
    private LocalDateTime avisoSairEm;

    // quem tocou em "Confirmo" depois do lembrete
    private LocalDateTime confirmadoPrestadorEm;
    private LocalDateTime confirmadoClienteEm;

    // "Estou a caminho": quando o profissional avisou e a previsão (15, 30, 45 ou 60 min)
    private LocalDateTime avisoCaminhoEm;
    private Integer previsaoChegadaMin;

    // null = ainda sem registro; true = compareceu (serviço concluído); false = faltou (a outra parte registrou)
    private Boolean prestadorCompareceu;
    private Boolean clienteCompareceu;

    // Valor que os dois combinaram, informado pelo profissional ao concluir (opcional). Aparece no histórico.
    @Column(precision = 10, scale = 2)
    private BigDecimal valorCombinado;

    // "Minha equipe": quando o site lembrou o cliente de agendar de novo depois deste serviço (uma vez só)
    private LocalDateTime lembreteRepetirEm;

    public enum Status {
        PENDENTE, CONFIRMADO, CONCLUIDO, CANCELADO
    }
}
