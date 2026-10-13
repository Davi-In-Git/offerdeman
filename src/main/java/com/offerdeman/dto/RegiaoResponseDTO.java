package com.offerdeman.dto;

import lombok.*;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class RegiaoResponseDTO {

    private String value;
    private String label;
    private String grupo;
    private String grupoKey;
}
