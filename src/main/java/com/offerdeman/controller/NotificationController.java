package com.offerdeman.controller;

import com.offerdeman.dto.NotificationResponseDTO;
import com.offerdeman.model.User;
import com.offerdeman.service.NotificationService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/notificacoes")
@RequiredArgsConstructor
public class NotificationController {

    private final NotificationService notificationService;

    @GetMapping
    public ResponseEntity<List<NotificationResponseDTO>> listar(@AuthenticationPrincipal User authenticatedUser) {
        return ResponseEntity.ok(notificationService.listarMinhas(authenticatedUser));
    }

    @GetMapping("/nao-lidas")
    public ResponseEntity<Long> naoLidas(@AuthenticationPrincipal User authenticatedUser) {
        return ResponseEntity.ok(notificationService.naoLidas(authenticatedUser));
    }

    @GetMapping("/conversas-novas")
    public ResponseEntity<Long> conversasNovas(@AuthenticationPrincipal User authenticatedUser) {
        return ResponseEntity.ok(notificationService.conversasNovas(authenticatedUser));
    }

    @PutMapping("/conversas/{conversaId}/lidas")
    public ResponseEntity<Void> marcarConversaLida(@PathVariable UUID conversaId,
                                                   @AuthenticationPrincipal User authenticatedUser) {
        notificationService.marcarConversaLida(conversaId, authenticatedUser);
        return ResponseEntity.noContent().build();
    }

    @PutMapping("/{id}/lida")
    public ResponseEntity<Void> marcarLida(@PathVariable UUID id,
                                           @AuthenticationPrincipal User authenticatedUser) {
        notificationService.marcarLida(id, authenticatedUser);
        return ResponseEntity.noContent().build();
    }

    @PutMapping("/lidas")
    public ResponseEntity<Void> marcarTodasLidas(@AuthenticationPrincipal User authenticatedUser) {
        notificationService.marcarTodasLidas(authenticatedUser);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> excluir(@PathVariable UUID id,
                                        @AuthenticationPrincipal User authenticatedUser) {
        notificationService.excluir(id, authenticatedUser);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping
    public ResponseEntity<Void> excluirTodas(@AuthenticationPrincipal User authenticatedUser) {
        notificationService.excluirTodas(authenticatedUser);
        return ResponseEntity.noContent().build();
    }
}
