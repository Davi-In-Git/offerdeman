package com.offerdeman.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class SuspenderUsuarioRequestDTO {

    @NotBlank(message = "Escolha o tempo de suspensão (2 dias, 1 semana, 1 mês ou 6 meses)")
    @Size(max = 30)
    private String duracao;

    @NotBlank(message = "Informe o motivo da suspensão")
    @Size(min = 5, max = 500, message = "O motivo deve ter entre 5 e 500 caracteres")
    private String motivo;
}
