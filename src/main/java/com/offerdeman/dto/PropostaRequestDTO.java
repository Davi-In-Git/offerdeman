package com.offerdeman.dto;

import lombok.*;

import java.math.BigDecimal;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PropostaRequestDTO {

    private BigDecimal valor;
    private Integer prazoHoras;
    private String mensagem;
}
