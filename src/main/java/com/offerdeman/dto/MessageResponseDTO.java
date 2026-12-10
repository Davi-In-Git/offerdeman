package com.offerdeman.dto;

import lombok.*;

import java.time.LocalDateTime;
import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class MessageResponseDTO {
    private UUID id;
    private UUID conversationId;
    private UUID senderId;
    private String senderNome;
    private String content;
    private LocalDateTime timestamp;
    // CODIGO, DADOS, PAGAMENTO, LINK ou WHATSAPP; null quando a mensagem não chamou atenção
    private String alerta;
}
