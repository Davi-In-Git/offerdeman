package com.offerdeman.dto;

import lombok.*;

import jakarta.validation.constraints.Size;
import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ReviewRequestDTO {

    private UUID agendamentoId;

    private Integer rating;

    @Size(max = 1000, message = "O comentário deve ter no máximo 1000 caracteres")
    private String comment;
}
