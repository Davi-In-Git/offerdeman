package com.offerdeman.model;

import lombok.*;

import jakarta.persistence.*;
import java.util.UUID;

/** "Minha equipe": um profissional que o cliente salvou (coração no cartão ou no perfil). */
@Entity
@Table(name = "favoritos",
    uniqueConstraints = @UniqueConstraint(name = "uk_favorito_cliente_prestador", columnNames = {"cliente_id", "prestador_id"}))
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Favorito extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "cliente_id", nullable = false)
    private User cliente;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "prestador_id", nullable = false)
    private Prestador prestador;
}
