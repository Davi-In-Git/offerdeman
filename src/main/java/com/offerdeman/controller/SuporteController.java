package com.offerdeman.controller;

import com.offerdeman.dto.SuporteDTOs;
import com.offerdeman.model.ChamadoSuporte;
import com.offerdeman.model.User;
import com.offerdeman.service.SuporteService;
import jakarta.servlet.http.HttpServletRequest;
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
@RequestMapping("/api/suporte")
@RequiredArgsConstructor
public class SuporteController {

    private final SuporteService suporteService;

    /** Público ou autenticado: envia relatório/chamado de suporte que chega direto no Painel Master Admin. */
    @PostMapping("/chamados")
    public ResponseEntity<SuporteDTOs.ChamadoItemDTO> criar(
            @RequestBody @Valid SuporteDTOs.CriarChamadoRequest dto,
            @AuthenticationPrincipal User user,
            HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(suporteService.criarChamado(dto, user, request.getRemoteAddr()));
    }

    @GetMapping("/tipos")
    public ResponseEntity<List<Map<String, String>>> tipos() {
        List<Map<String, String>> lista = Arrays.stream(ChamadoSuporte.Tipo.values())
            .map(t -> Map.of("value", t.name(), "label", t.getLabel()))
            .toList();
        return ResponseEntity.ok(lista);
    }

    @GetMapping("/meus")
    public ResponseEntity<List<SuporteDTOs.ChamadoItemDTO>> meus(@AuthenticationPrincipal User user) {
        return ResponseEntity.ok(suporteService.listarMeus(user));
    }

    @GetMapping("/chamados/{id}/mensagens")
    public ResponseEntity<List<SuporteDTOs.MensagemItemDTO>> listarMensagens(
            @PathVariable UUID id,
            @AuthenticationPrincipal User user) {
        return ResponseEntity.ok(suporteService.listarMensagensUsuario(id, user));
    }

    @PostMapping("/chamados/{id}/mensagens")
    public ResponseEntity<SuporteDTOs.MensagemItemDTO> enviarMensagem(
            @PathVariable UUID id,
            @RequestBody @Valid SuporteDTOs.EnviarMensagemRequest dto,
            @AuthenticationPrincipal User user) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(suporteService.enviarMensagemUsuario(id, dto, user));
    }
}
