package com.offerdeman.dto;

import lombok.*;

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
    private String regiaoAtendimento;
    private String cep;
    private String logradouro;
    private String descricao;
    private String fotoPerfil;
    private boolean ativo;
    private Double mediaAvaliacoes;
    private Integer totalAvaliacoes;
}
