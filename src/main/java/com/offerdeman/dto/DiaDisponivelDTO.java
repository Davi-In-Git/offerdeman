package com.offerdeman.dto;

import lombok.*;

import java.time.LocalDate;
import java.util.List;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DiaDisponivelDTO {

    private int mes;
    private int ano;
    private List<DiaInfo> dias;

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class DiaInfo {
        private int dia;
        private LocalDate data;
        private int totalSlots;
        private boolean temAgendamento;
    }
}
