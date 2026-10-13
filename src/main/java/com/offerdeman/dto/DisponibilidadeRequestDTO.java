package com.offerdeman.dto;

import lombok.*;

import java.time.LocalTime;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DisponibilidadeRequestDTO {

    private Integer diaSemana;
    private LocalTime horaInicio;
    private LocalTime horaFim;
}
