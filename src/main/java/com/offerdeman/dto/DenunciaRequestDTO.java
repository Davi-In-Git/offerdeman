package com.offerdeman.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class DenunciaRequestDTO {

    @NotBlank(message = "Selecione o motivo da denúncia")
    @Size(max = 40)
    private String motivo;

    @NotBlank(message = "Explique o motivo da denúncia para a equipe analisar")
    @Size(min = 10, max = 1000, message = "A explicação deve ter entre 10 e 1000 caracteres")
    private String descricao;
}
