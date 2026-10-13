package com.offerdeman.dto;

import lombok.*;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class IaRequestDTO {

    private String categoria;
    private String regiao;
    private String observacao;
}
