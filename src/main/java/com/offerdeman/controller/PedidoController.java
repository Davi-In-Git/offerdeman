package com.offerdeman.controller;

import com.offerdeman.dto.PedidoRequestDTO;
import com.offerdeman.dto.PedidoResponseDTO;
import com.offerdeman.model.User;
import com.offerdeman.service.PedidoService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/pedidos")
@RequiredArgsConstructor
public class PedidoController {

    private final PedidoService pedidoService;

    @PostMapping
    public ResponseEntity<PedidoResponseDTO> criar(@RequestBody @Valid PedidoRequestDTO dto,
                                                   @AuthenticationPrincipal User authenticatedUser) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(pedidoService.criar(dto, authenticatedUser));
    }

    @PutMapping("/{id}")
    public ResponseEntity<PedidoResponseDTO> atualizar(@PathVariable UUID id,
                                                       @RequestBody @Valid PedidoRequestDTO dto,
                                                       @AuthenticationPrincipal User authenticatedUser) {
        return ResponseEntity.ok(pedidoService.atualizar(id, dto, authenticatedUser));
    }

    @GetMapping("/abertos")
    public ResponseEntity<List<PedidoResponseDTO>> listarAbertos(@RequestParam(required = false) String categoria,
                                                                 @AuthenticationPrincipal User authenticatedUser) {
        return ResponseEntity.ok(pedidoService.listarAbertos(categoria, authenticatedUser));
    }

    @GetMapping("/{id}")
    public ResponseEntity<PedidoResponseDTO> buscarPorId(@PathVariable UUID id,
                                                         @AuthenticationPrincipal User authenticatedUser) {
        return ResponseEntity.ok(pedidoService.buscarPorId(id, authenticatedUser));
    }

    @GetMapping("/me")
    public ResponseEntity<List<PedidoResponseDTO>> listarMeus(@AuthenticationPrincipal User authenticatedUser) {
        return ResponseEntity.ok(pedidoService.listarMeus(authenticatedUser));
    }
}
