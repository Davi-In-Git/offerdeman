package com.offerdeman.dto;

import lombok.*;

import java.time.LocalDateTime;
import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ConversationResponseDTO {
    private UUID id;
    private UUID clienteId;
    private String clienteNome;
    private UUID prestadorId;
    private String prestadorNome;
    private String prestadorCategoria;
    private String ultimaMensagem;
    private LocalDateTime ultimaAtualizacao;
}
