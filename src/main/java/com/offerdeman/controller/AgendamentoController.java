package com.offerdeman.controller;

import com.offerdeman.dto.AgendamentoRequestDTO;
import com.offerdeman.dto.AgendamentoResponseDTO;
import com.offerdeman.model.User;
import com.offerdeman.service.AgendamentoService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/agendamentos")
@RequiredArgsConstructor
public class AgendamentoController {

    private final AgendamentoService agendamentoService;

    @PostMapping
    public ResponseEntity<AgendamentoResponseDTO> criar(@RequestBody AgendamentoRequestDTO dto,
                                                        @AuthenticationPrincipal User authenticatedUser) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(agendamentoService.criar(dto, authenticatedUser));
    }

    @PutMapping("/{id}")
    public ResponseEntity<AgendamentoResponseDTO> atualizar(@PathVariable UUID id,
                                                            @RequestBody AgendamentoRequestDTO dto,
                                                            @AuthenticationPrincipal User authenticatedUser) {
        return ResponseEntity.ok(agendamentoService.atualizar(id, dto, authenticatedUser));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> cancelar(@PathVariable UUID id,
                                         @AuthenticationPrincipal User authenticatedUser) {
        agendamentoService.cancelar(id, authenticatedUser);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/me")
    public ResponseEntity<List<AgendamentoResponseDTO>> listarMeus(@AuthenticationPrincipal User authenticatedUser) {
        return ResponseEntity.ok(agendamentoService.listarMeus(authenticatedUser));
    }
}
