package com.offerdeman.controller;

import com.offerdeman.dto.ACaminhoRequestDTO;
import com.offerdeman.dto.AgendamentoRequestDTO;
import com.offerdeman.dto.AgendamentoResponseDTO;
import com.offerdeman.model.User;
import com.offerdeman.service.AgendamentoService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/agendamentos")
@RequiredArgsConstructor
public class AgendamentoController {

    private final AgendamentoService agendamentoService;

    @PostMapping
    public ResponseEntity<AgendamentoResponseDTO> criar(@RequestBody @Valid AgendamentoRequestDTO dto,
                                                        @AuthenticationPrincipal User authenticatedUser) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(agendamentoService.criar(dto, authenticatedUser));
    }

    @PutMapping("/{id}")
    public ResponseEntity<AgendamentoResponseDTO> atualizar(@PathVariable UUID id,
                                                            @RequestBody @Valid AgendamentoRequestDTO dto,
                                                            @AuthenticationPrincipal User authenticatedUser) {
        return ResponseEntity.ok(agendamentoService.atualizar(id, dto, authenticatedUser));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> cancelar(@PathVariable UUID id,
                                         @AuthenticationPrincipal User authenticatedUser) {
        agendamentoService.cancelar(id, authenticatedUser);
        return ResponseEntity.noContent().build();
    }

    // Anti-furo
    @PostMapping("/{id}/confirmar-presenca")
    public ResponseEntity<AgendamentoResponseDTO> confirmarPresenca(@PathVariable UUID id,
                                                                    @AuthenticationPrincipal User authenticatedUser) {
        return ResponseEntity.ok(agendamentoService.confirmarPresenca(id, authenticatedUser));
    }

    @PostMapping("/{id}/a-caminho")
    public ResponseEntity<AgendamentoResponseDTO> aCaminho(@PathVariable UUID id,
                                                           @RequestBody @Valid ACaminhoRequestDTO dto,
                                                           @AuthenticationPrincipal User authenticatedUser) {
        return ResponseEntity.ok(agendamentoService.avisarACaminho(id, dto.getMinutos(), authenticatedUser));
    }

    @PostMapping("/{id}/nao-compareceu")
    public ResponseEntity<AgendamentoResponseDTO> naoCompareceu(@PathVariable UUID id,
                                                                @AuthenticationPrincipal User authenticatedUser) {
        return ResponseEntity.ok(agendamentoService.registrarFalta(id, authenticatedUser));
    }

    @GetMapping("/avaliacoes-pendentes")
    public ResponseEntity<List<AgendamentoResponseDTO>> avaliacoesPendentes(@AuthenticationPrincipal User authenticatedUser) {
        return ResponseEntity.ok(agendamentoService.listarPendentesDeAvaliacao(authenticatedUser));
    }

    @GetMapping("/me")
    public ResponseEntity<List<AgendamentoResponseDTO>> listarMeus(@AuthenticationPrincipal User authenticatedUser) {
        return ResponseEntity.ok(agendamentoService.listarMeus(authenticatedUser));
    }
}
