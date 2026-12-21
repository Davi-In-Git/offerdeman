package com.offerdeman.dto;

import lombok.*;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PropostaRequestDTO {

    @DecimalMin(value = "1.00", message = "O valor da proposta deve ser de pelo menos R$ 1,00")
    @DecimalMax(value = "1000000.00", message = "O valor da proposta deve ser de no máximo R$ 1.000.000,00")
    @Digits(integer = 7, fraction = 2, message = "Use no máximo 2 casas decimais no valor")
    private BigDecimal valor;

    @Min(value = 1, message = "O prazo deve ser de pelo menos 1 hora")
    @Max(value = 8760, message = "O prazo deve ser de no máximo 1 ano (8760 horas)")
    private Integer prazoHoras;

    @Size(max = 1000, message = "A mensagem deve ter no máximo 1000 caracteres")
    private String mensagem;
}
