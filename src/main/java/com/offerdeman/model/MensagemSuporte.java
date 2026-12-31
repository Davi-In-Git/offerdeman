package com.offerdeman.model;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;
import java.util.UUID;

/** Mensagem trocada dentro de um chamado de suporte (chat direto entre Administração e Cliente/Prestador). */
@Entity
@Table(name = "mensagens_suporte")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class MensagemSuporte extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "chamado_id", nullable = false)
    private ChamadoSuporte chamado;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "autor_id")
    private User autor;

    @Column(nullable = false, length = 150)
    private String autorNome;

    @Column(nullable = false)
    private boolean deAdmin;

    @Column(nullable = false, length = 1500)
    private String conteudo;

    @Column(nullable = false)
    private LocalDateTime enviadaEm;
}
