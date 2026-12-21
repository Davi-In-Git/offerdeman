package com.offerdeman.model;

import lombok.*;

import jakarta.persistence.*;
import java.util.UUID;

@Entity
@Table(name = "notifications")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Notification extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "usuario_id", nullable = false)
    private User usuario;

    @Column(length = 30)
    private String tipo;

    @Column(columnDefinition = "TEXT")
    private String mensagem;

    @Column(length = 500)
    private String link;

    @Column(nullable = false)
    private boolean lida;
}
