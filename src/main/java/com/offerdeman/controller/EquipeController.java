package com.offerdeman.controller;

import com.offerdeman.dto.EquipeMembroDTO;
import com.offerdeman.dto.HistoricoServicoDTO;
import com.offerdeman.model.User;
import com.offerdeman.service.EquipeService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

/** "Minha equipe" do cliente logado (todas as rotas exigem login, pela regra geral do SecurityConfig). */
@RestController
@RequestMapping("/api/equipe")
@RequiredArgsConstructor
public class EquipeController {

    private final EquipeService equipeService;

    @GetMapping
    public ResponseEntity<List<EquipeMembroDTO>> listar(@AuthenticationPrincipal User user) {
        return ResponseEntity.ok(equipeService.listar(user));
    }

    @GetMapping("/ids")
    public ResponseEntity<List<UUID>> ids(@AuthenticationPrincipal User user) {
        return ResponseEntity.ok(equipeService.listarIds(user));
    }

    @GetMapping("/historico")
    public ResponseEntity<List<HistoricoServicoDTO>> historico(@AuthenticationPrincipal User user) {
        return ResponseEntity.ok(equipeService.historico(user));
    }

    @PutMapping("/{prestadorId}")
    public ResponseEntity<Void> adicionar(@PathVariable UUID prestadorId, @AuthenticationPrincipal User user) {
        equipeService.adicionar(prestadorId, user);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/{prestadorId}")
    public ResponseEntity<Void> remover(@PathVariable UUID prestadorId, @AuthenticationPrincipal User user) {
        equipeService.remover(prestadorId, user);
        return ResponseEntity.noContent().build();
    }
}
