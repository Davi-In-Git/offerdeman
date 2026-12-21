package com.offerdeman.controller;

import com.offerdeman.dto.PropostaRequestDTO;
import com.offerdeman.dto.PropostaResponseDTO;
import com.offerdeman.model.User;
import com.offerdeman.service.PropostaService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class PropostaController {

    private final PropostaService propostaService;

    @PostMapping("/pedidos/{pedidoId}/propostas")
    public ResponseEntity<PropostaResponseDTO> criar(@PathVariable UUID pedidoId,
                                                     @RequestBody @Valid PropostaRequestDTO dto,
                                                     @AuthenticationPrincipal User authenticatedUser) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(propostaService.criar(pedidoId, dto, authenticatedUser));
    }

    @GetMapping("/pedidos/{pedidoId}/propostas")
    public ResponseEntity<List<PropostaResponseDTO>> listar(@PathVariable UUID pedidoId,
                                                            @AuthenticationPrincipal User authenticatedUser) {
        return ResponseEntity.ok(propostaService.listarPorPedido(pedidoId, authenticatedUser));
    }

    @PutMapping("/propostas/{id}/aceitar")
    public ResponseEntity<PropostaResponseDTO> aceitar(@PathVariable UUID id,
                                                       @AuthenticationPrincipal User authenticatedUser) {
        return ResponseEntity.ok(propostaService.aceitar(id, authenticatedUser));
    }
}
