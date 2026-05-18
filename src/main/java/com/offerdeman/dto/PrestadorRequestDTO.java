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

    @NotBlank(message = "Categoria é obrigatória")
    private String categoria;

    @NotBlank(message = "Região de atendimento é obrigatória")
    private String regiaoAtendimento;

    @Size(max = 2000, message = "Descrição deve ter no máximo 2000 caracteres")
    private String descricao;

    @Size(max = 500, message = "URL da foto deve ter no máximo 500 caracteres")
    private String fotoPerfil;
}
