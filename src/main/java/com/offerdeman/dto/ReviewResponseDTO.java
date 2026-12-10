package com.offerdeman.dto;

import lombok.*;

import java.time.LocalDateTime;
import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ReviewResponseDTO {
    private UUID id;
    private String clienteNome;
    private int rating;
    private String comment;
    private LocalDateTime createdAt;
    // true quando a avaliação nasceu de um serviço contratado e concluído pelo Offerdeman
    private boolean verificada;
}
