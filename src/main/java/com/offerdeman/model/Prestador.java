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

    @Column(length = 50)
    @Enumerated(EnumType.STRING)
    private RegiaoAtendimento regiaoAtendimento;

    @Column(length = 9)
    private String cep;

    @Column(length = 200)
    private String logradouro;

    @Column(columnDefinition = "TEXT")
    private String descricao;

    @Column(length = 500)
    private String fotoPerfil;

    @Column(length = 20)
    private String telefone;

    @Column(nullable = false)
    @Builder.Default
    private boolean ativo = true;

    public enum Categoria {
        DIARISTA, ELETRICISTA, ENCANADOR, PINTOR, OUTROS
    }

    public enum RegiaoAtendimento {
        ASA_SUL, ASA_NORTE, LAGO_SUL, LAGO_NORTE,
        TAGUATINGA, CEILANDIA, GUARA, AGUAS_CLARAS,
        SAMAMBAIA, GAMA, SOBRADINHO, PLANALTINA,
        BRAZLANDIA, RECANTO_DAS_EMAS, RIACHO_FUNDO, SANTA_MARIA,
        SAO_SEBASTIAO, PARANOA, NUCLEO_BANDEIRANTE, CANDANGOLANDIA,
        CRUZEIRO, SUDOESTE, OCTOGONAL, VARJAO,
        PARK_WAY, JARDIM_BOTANICO, LAGO_OESTE
    }
}
