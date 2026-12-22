package com.offerdeman.dto;

import lombok.*;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AgendamentoRequestDTO {

    private UUID prestadorId;
    private LocalDate data;
    private LocalTime horaInicio;
    @Size(max = 20, message = "Status inválido")
    private String status;

    // Valor combinado com o cliente, informado pelo profissional ao concluir (opcional)
    @DecimalMin(value = "0.01", message = "O valor combinado precisa ser maior que zero")
    @DecimalMax(value = "100000", message = "O valor combinado pode ser no máximo R$ 100.000")
    @Digits(integer = 6, fraction = 2, message = "Use no máximo 2 casas decimais no valor")
    private BigDecimal valorCombinado;
}
