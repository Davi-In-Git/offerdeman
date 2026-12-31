package com.offerdeman.dto;

import jakarta.validation.constraints.NotNull;
import lombok.*;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class VerificarRequestDTO {

    @NotNull(message = "Informe o status de verificação")
    private Boolean verificado;
}
