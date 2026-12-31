package com.offerdeman.controller;

import com.offerdeman.dto.DispositivoDTO;
import com.offerdeman.dto.LocalizacaoRequestDTO;
import com.offerdeman.model.User;
import com.offerdeman.service.SessaoService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Configurações → Meus dispositivos. */
@RestController
@RequestMapping("/api/dispositivos")
@RequiredArgsConstructor
public class DispositivoController {

    private final SessaoService sessaoService;

    @GetMapping
    public ResponseEntity<List<DispositivoDTO>> listar(
            @AuthenticationPrincipal User authenticatedUser,
            @RequestAttribute(name = SessaoService.SESSAO_ATUAL, required = false) UUID sessaoAtual) {
        return ResponseEntity.ok(sessaoService.listar(authenticatedUser, sessaoAtual));
    }

    @PutMapping("/atual/localizacao")
    public ResponseEntity<Map<String, String>> informarLocalizacao(
            @Valid @RequestBody LocalizacaoRequestDTO posicao,
            @AuthenticationPrincipal User authenticatedUser,
            @RequestAttribute(name = SessaoService.SESSAO_ATUAL, required = false) UUID sessaoAtual) {
        return ResponseEntity.ok(Collections.singletonMap("regiao",
            sessaoService.informarLocalizacao(sessaoAtual, authenticatedUser, posicao)));
    }

    @DeleteMapping("/{id}/registro")
    public ResponseEntity<Void> remover(
            @PathVariable UUID id,
            @AuthenticationPrincipal User authenticatedUser,
            @RequestAttribute(name = SessaoService.SESSAO_ATUAL, required = false) UUID sessaoAtual) {
        sessaoService.remover(id, authenticatedUser, sessaoAtual);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> encerrar(
            @PathVariable UUID id,
            @AuthenticationPrincipal User authenticatedUser,
            @RequestAttribute(name = SessaoService.SESSAO_ATUAL, required = false) UUID sessaoAtual) {
        sessaoService.encerrar(id, authenticatedUser, sessaoAtual);
        return ResponseEntity.noContent().build();
    }
}
