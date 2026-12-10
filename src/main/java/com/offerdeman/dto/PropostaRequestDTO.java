package com.offerdeman.dto;

import lombok.*;

import javax.validation.constraints.Size;
import java.math.BigDecimal;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PropostaRequestDTO {

    private BigDecimal valor;
    private Integer prazoHoras;

    @Size(max = 1000, message = "A mensagem deve ter no máximo 1000 caracteres")
    private String mensagem;
}
