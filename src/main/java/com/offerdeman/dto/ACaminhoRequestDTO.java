package com.offerdeman.dto;

import lombok.*;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class ACaminhoRequestDTO {

    // previsão de chegada: 15, 30, 45 ou 60 (validado no serviço)
    private Integer minutos;
}
