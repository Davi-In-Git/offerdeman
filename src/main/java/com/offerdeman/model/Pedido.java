package com.offerdeman.model;

import lombok.*;
import org.hibernate.annotations.GenericGenerator;

import javax.persistence.*;
import java.math.BigDecimal;
import java.util.UUID;

@Entity
@Table(name = "pedidos")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Pedido extends BaseEntity {

    @Id
    @GeneratedValue(generator = "uuid2")
    @GenericGenerator(name = "uuid2", strategy = "uuid2")
    @Column(columnDefinition = "BINARY(16)")
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "cliente_id", nullable = false)
    private User cliente;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "prestador_id")
    private Prestador prestador;

    @Column(length = 50)
    @Enumerated(EnumType.STRING)
    private Prestador.Categoria categoria;

    @Column(length = 50)
    @Enumerated(EnumType.STRING)
    private Prestador.RegiaoAtendimento regiao;

    @Column(columnDefinition = "TEXT")
    private String descricao;

    @Column(nullable = false)
    @Enumerated(EnumType.STRING)
    @Builder.Default
    private Status status = Status.ABERTO;

    @Column(precision = 10, scale = 2)
    private BigDecimal valor;

    public enum Status {
        ABERTO, EM_ANDAMENTO, CONCLUIDO, CANCELADO
    }
}
