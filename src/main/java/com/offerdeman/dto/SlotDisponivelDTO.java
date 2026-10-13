package com.offerdeman.dto;

import lombok.*;

import java.time.LocalTime;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SlotDisponivelDTO {

    private LocalTime horaInicio;
    private LocalTime horaFim;
}
