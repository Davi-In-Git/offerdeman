package com.offerdeman.model;

import lombok.*;
import org.hibernate.annotations.GenericGenerator;

import javax.persistence.*;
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
    @GeneratedValue(generator = "uuid2")
    @GenericGenerator(name = "uuid2", strategy = "uuid2")
    @Column(columnDefinition = "BINARY(16)")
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
    @Enumerated(EnumType.STRING)
    @Builder.Default
    private Status status = Status.PENDENTE;

    // ---- Anti-furo: lembrete da véspera, "estou a caminho" e registro de comparecimento ----

    // quando o site avisou os dois (18 h da véspera) e quando avisou o cliente que o profissional não confirmou (21 h)
    private LocalDateTime lembreteEnviadoEm;
    private LocalDateTime alertaSemConfirmacaoEm;

    // quem tocou em "Confirmo" depois do lembrete
    private LocalDateTime confirmadoPrestadorEm;
    private LocalDateTime confirmadoClienteEm;

    // "Estou a caminho": quando o profissional avisou e a previsão (15, 30, 45 ou 60 min)
    private LocalDateTime avisoCaminhoEm;
    private Integer previsaoChegadaMin;

    // null = ainda sem registro; true = compareceu (serviço concluído); false = faltou (a outra parte registrou)
    private Boolean prestadorCompareceu;
    private Boolean clienteCompareceu;

    public enum Status {
        PENDENTE, CONFIRMADO, CONCLUIDO, CANCELADO
    }
}
