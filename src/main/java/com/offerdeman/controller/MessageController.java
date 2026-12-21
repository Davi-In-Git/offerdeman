package com.offerdeman.controller;

import com.offerdeman.dto.MessageRequestDTO;
import com.offerdeman.dto.MessageResponseDTO;
import com.offerdeman.model.User;
import com.offerdeman.security.LimitadorDeTentativas;
import com.offerdeman.service.MessageService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import jakarta.validation.Valid;
import java.time.Duration;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/conversas/{conversationId}/mensagens")
@RequiredArgsConstructor
public class MessageController {

    // Contra spam no chat: 30 mensagens por minuto já é bem mais rápido do que alguém digita
    static final int MAXIMO_MENSAGENS_POR_MINUTO = 30;

    private final MessageService messageService;
    private final LimitadorDeTentativas limitador;

    @PostMapping
    public ResponseEntity<MessageResponseDTO> enviar(@PathVariable UUID conversationId,
                                                      @RequestBody @Valid MessageRequestDTO dto,
                                                      @AuthenticationPrincipal User authenticatedUser) {
        limitador.consumir("mensagem", authenticatedUser.getId().toString(), MAXIMO_MENSAGENS_POR_MINUTO,
            Duration.ofMinutes(1));
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(messageService.enviar(conversationId, dto, authenticatedUser));
    }

    @GetMapping
    public ResponseEntity<List<MessageResponseDTO>> listar(@PathVariable UUID conversationId,
                                                            @AuthenticationPrincipal User authenticatedUser) {
        return ResponseEntity.ok(messageService.listar(conversationId, authenticatedUser));
    }
}
