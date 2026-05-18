package com.offerdeman.model;

import lombok.*;
import org.hibernate.annotations.GenericGenerator;

import javax.persistence.*;
import java.util.UUID;

@Entity
@Table(name = "prestadores")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Prestador extends BaseEntity {

    @Id
    @GeneratedValue(generator = "uuid2")
    @GenericGenerator(name = "uuid2", strategy = "uuid2")
    @Column(columnDefinition = "BINARY(16)")
    private UUID id;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "usuario_id", nullable = false, unique = true)
    private User usuario;

    @Column(nullable = false, length = 50)
    @Enumerated(EnumType.STRING)
    private Categoria categoria;

    @Column(nullable = false, length = 50)
    @Enumerated(EnumType.STRING)
    private RegiaoAtendimento regiaoAtendimento;

    @Column(columnDefinition = "TEXT")
    private String descricao;

    @Column(length = 500)
    private String fotoPerfil;

    @Column(nullable = false)
    @Builder.Default
    private boolean ativo = true;

    public enum Categoria {
        DIARISTA, ELETRICISTA, ENCANADOR, PINTOR, OUTROS
    }

    public enum RegiaoAtendimento {
        ASA_SUL, LAGO_SUL, ASA_NORTE, LAGO_NORTE
    }
}
