package com.offerdeman.model;

import lombok.*;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.util.UUID;

@Entity
@Table(name = "proposta", uniqueConstraints = {
    @UniqueConstraint(columnNames = {"pedido_id", "prestador_id"})
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Proposta extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "pedido_id", nullable = false)
    private Pedido pedido;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "prestador_id", nullable = false)
    private Prestador prestador;

    @Column(precision = 10, scale = 2)
    private BigDecimal valor;

    private Integer prazoHoras;

    @Column(columnDefinition = "TEXT")
    private String mensagem;

    @Column(nullable = false)
    @Builder.Default
    private Status status = Status.ENVIADA;

    public enum Status {
        ENVIADA, ACEITA, RECUSADA
    }
}
