package com.offerdeman.controller;

import com.offerdeman.dto.MessageRequestDTO;
import com.offerdeman.dto.MessageResponseDTO;
import com.offerdeman.model.User;
import com.offerdeman.service.MessageService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import javax.validation.Valid;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/conversas/{conversationId}/mensagens")
@RequiredArgsConstructor
public class MessageController {

    private final MessageService messageService;

    @PostMapping
    public ResponseEntity<MessageResponseDTO> enviar(@PathVariable UUID conversationId,
                                                      @RequestBody @Valid MessageRequestDTO dto,
                                                      @AuthenticationPrincipal User authenticatedUser) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(messageService.enviar(conversationId, dto, authenticatedUser));
    }

    @GetMapping
    public ResponseEntity<List<MessageResponseDTO>> listar(@PathVariable UUID conversationId,
                                                            @AuthenticationPrincipal User authenticatedUser) {
        return ResponseEntity.ok(messageService.listar(conversationId, authenticatedUser));
    }
}
