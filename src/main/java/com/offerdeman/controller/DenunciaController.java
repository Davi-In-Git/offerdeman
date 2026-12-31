package com.offerdeman.controller;

import com.offerdeman.dto.AdminDTOs;
import com.offerdeman.dto.DenunciaRequestDTO;
import com.offerdeman.model.DenunciaConversa;
import com.offerdeman.model.User;
import com.offerdeman.service.DenunciaService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class DenunciaController {

    private final DenunciaService denunciaService;

    @PostMapping("/conversas/{id}/denunciar")
    public ResponseEntity<AdminDTOs.DenunciaItemDTO> denunciar(
            @PathVariable UUID id,
            @RequestBody @Valid DenunciaRequestDTO dto,
            @AuthenticationPrincipal User user) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(denunciaService.denunciarConversa(id, dto, user));
    }

    @GetMapping("/denuncias/motivos")
    public ResponseEntity<List<Map<String, String>>> motivos() {
        List<Map<String, String>> lista = Arrays.stream(DenunciaConversa.Motivo.values())
            .map(m -> Map.of("value", m.name(), "label", m.getLabel()))
            .toList();
        return ResponseEntity.ok(lista);
    }
}
