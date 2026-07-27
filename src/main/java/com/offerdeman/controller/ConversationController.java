package com.offerdeman.controller;

import com.offerdeman.dto.ConversationResponseDTO;
import com.offerdeman.model.User;
import com.offerdeman.service.ConversationService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/conversas")
@RequiredArgsConstructor
public class ConversationController {

    private final ConversationService conversationService;

    @PostMapping("/{prestadorId}")
    public ResponseEntity<ConversationResponseDTO> criar(@PathVariable UUID prestadorId,
                                                          @AuthenticationPrincipal User authenticatedUser) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(conversationService.criar(prestadorId, authenticatedUser));
    }

    @GetMapping("/cliente")
    public ResponseEntity<List<ConversationResponseDTO>> listarPorCliente(@AuthenticationPrincipal User authenticatedUser) {
        return ResponseEntity.ok(conversationService.listarPorCliente(authenticatedUser));
    }

    @GetMapping("/prestador")
    public ResponseEntity<List<ConversationResponseDTO>> listarPorPrestador(@AuthenticationPrincipal User authenticatedUser) {
        return ResponseEntity.ok(conversationService.listarPorPrestador(authenticatedUser));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deletar(@PathVariable UUID id,
                                         @AuthenticationPrincipal User authenticatedUser) {
        conversationService.deletar(id, authenticatedUser);
        return ResponseEntity.noContent().build();
    }
}
