package com.offerdeman.dto;

import lombok.*;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Size;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PrestadorRequestDTO {

    private String categoria;

    private String regiaoAtendimento;

    private String cep;

    private String logradouro;

    @Size(max = 2000, message = "Descrição deve ter no máximo 2000 caracteres")
    private String descricao;

    @Size(max = 500, message = "URL da foto deve ter no máximo 500 caracteres")
    private String fotoPerfil;

    @Size(max = 20, message = "Telefone deve ter no máximo 20 caracteres")
    private String telefone;

    private Boolean ativo;
}
