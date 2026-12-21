package com.offerdeman.dto;

import lombok.*;

import jakarta.validation.constraints.Size;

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
}
