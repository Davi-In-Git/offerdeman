package com.offerdeman.dto;

import lombok.*;

import java.util.List;
import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PrestadorResponseDTO {

    private UUID id;
    private UUID usuarioId;
    private String usuarioNome;
    private String usuarioEmail;
    private String categoria;
    private String categoriaLabel;

    // Áreas de atendimento, como foram escolhidas (para preencher o formulário de edição)
    private boolean atendeTodoDf;
    private List<String> regioesInteiras;
    private List<String> locais;
    // ...e em texto pronto para mostrar: lista completa e versão curta para cards
    private List<String> areasAtendimento;
    private String areasResumo;

    private String cep;
    private String logradouro;
    private String descricao;
    private String fotoPerfil;
    private boolean ativo;
    private boolean verificado;
    private Double mediaAvaliacoes;
    private Integer totalAvaliacoes;
    private Integer tempoMedioRespostaMinutos;
}
