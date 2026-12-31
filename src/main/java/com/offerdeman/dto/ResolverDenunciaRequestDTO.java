package com.offerdeman.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class ResolverDenunciaRequestDTO {

    @NotBlank(message = "Informe o novo status da denúncia")
    @Size(max = 30)
    private String status;

    @Size(max = 1000, message = "A observação pode ter no máximo 1000 caracteres")
    private String observacaoAdmin;
}
