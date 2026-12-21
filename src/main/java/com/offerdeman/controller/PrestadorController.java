package com.offerdeman.controller;

import com.offerdeman.dto.PrestadorRequestDTO;
import com.offerdeman.dto.PrestadorResponseDTO;
import com.offerdeman.dto.VerificarRequestDTO;
import com.offerdeman.model.User;
import com.offerdeman.service.PrestadorService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/prestadores")
@RequiredArgsConstructor
public class PrestadorController {

    private final PrestadorService prestadorService;

    @PostMapping
    public ResponseEntity<PrestadorResponseDTO> criar(@RequestBody @Valid PrestadorRequestDTO dto,
                                                       @AuthenticationPrincipal User authenticatedUser) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(prestadorService.criar(dto, authenticatedUser));
    }

    @PutMapping("/{id}")
    public ResponseEntity<PrestadorResponseDTO> atualizar(@PathVariable UUID id,
                                                           @RequestBody @Valid PrestadorRequestDTO dto,
                                                           @AuthenticationPrincipal User authenticatedUser) {
        return ResponseEntity.ok(prestadorService.atualizar(id, dto, authenticatedUser));
    }

    @GetMapping("/{id}")
    public ResponseEntity<PrestadorResponseDTO> buscarPorId(@PathVariable UUID id) {
        return ResponseEntity.ok(prestadorService.buscarPorId(id));
    }

    @GetMapping("/me")
    public ResponseEntity<PrestadorResponseDTO> me(@AuthenticationPrincipal User authenticatedUser) {
        return ResponseEntity.ok(prestadorService.buscarPorUsuario(authenticatedUser));
    }

    // Rota pública: sem login volta todo mundo; com login de cliente, só quem atende o local dele.
    @GetMapping
    public ResponseEntity<List<PrestadorResponseDTO>> listarAtivos(
            @RequestParam(required = false) String categoria,
            @AuthenticationPrincipal User solicitante) {
        return ResponseEntity.ok(prestadorService.listarAtivos(categoria, solicitante));
    }

    @GetMapping("/disponiveis-hoje")
    public ResponseEntity<List<UUID>> disponiveisHoje(
            @RequestParam(required = false) String categoria,
            @AuthenticationPrincipal User solicitante) {
        return ResponseEntity.ok(prestadorService.listarDisponiveisHoje(categoria, solicitante));
    }

    @PatchMapping("/{id}/verificar")
    public ResponseEntity<PrestadorResponseDTO> verificar(@PathVariable UUID id,
                                                           @RequestBody VerificarRequestDTO dto,
                                                           @AuthenticationPrincipal User authenticatedUser) {
        return ResponseEntity.ok(prestadorService.verificar(id, dto.isVerificado(), authenticatedUser));
    }
}
