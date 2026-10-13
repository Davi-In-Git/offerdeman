package com.offerdeman.controller;

import com.offerdeman.dto.DiaDisponivelDTO;
import com.offerdeman.dto.DisponibilidadeRequestDTO;
import com.offerdeman.dto.SlotDisponivelDTO;
import com.offerdeman.model.User;
import com.offerdeman.service.DisponibilidadeService;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class DisponibilidadeController {

    private final DisponibilidadeService disponibilidadeService;

    @GetMapping("/prestadores/{prestadorId}/disponibilidade")
    public ResponseEntity<List<SlotDisponivelDTO>> listarSlots(
            @PathVariable UUID prestadorId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate data) {
        return ResponseEntity.ok(disponibilidadeService.listarSlotsLivres(prestadorId, data));
    }

    @GetMapping("/prestadores/{prestadorId}/dias-disponiveis")
    public ResponseEntity<DiaDisponivelDTO> listarDiasDisponiveis(
            @PathVariable UUID prestadorId,
            @RequestParam int mes,
            @RequestParam int ano) {
        return ResponseEntity.ok(disponibilidadeService.listarDiasDisponiveis(prestadorId, mes, ano));
    }

    @GetMapping("/prestadores/me/disponibilidade")
    public ResponseEntity<List<DisponibilidadeRequestDTO>> listarMinhaDisponibilidade(
            @AuthenticationPrincipal User authenticatedUser) {
        return ResponseEntity.ok(disponibilidadeService.listarDoPrestador(authenticatedUser));
    }

    @PutMapping("/prestadores/me/disponibilidade")
    public ResponseEntity<List<DisponibilidadeRequestDTO>> configurar(
            @RequestBody List<DisponibilidadeRequestDTO> disponibilidades,
            @AuthenticationPrincipal User authenticatedUser) {
        return ResponseEntity.ok(disponibilidadeService.configurar(authenticatedUser, disponibilidades));
    }
}
