package com.offerdeman.dto;

import lombok.*;

import java.time.LocalDateTime;
import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class NotificationResponseDTO {

    private UUID id;
    private String tipo;
    private String mensagem;
    private String link;
    private boolean lida;
    private LocalDateTime createdAt;
}
