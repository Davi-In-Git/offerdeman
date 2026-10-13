package com.offerdeman.dto;

import lombok.*;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CategoriaResponseDTO {

    private String value;
    private String label;
    private String icone;
    private boolean destaque;
}
