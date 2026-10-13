package com.offerdeman.dto;

import lombok.*;

import java.math.BigDecimal;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class EstimativaPrecoDTO {

    private BigDecimal precoMinimo;
    private BigDecimal precoMedio;
    private BigDecimal precoMaximo;
    private Integer baseadoEm;
    private String escopo;
}
