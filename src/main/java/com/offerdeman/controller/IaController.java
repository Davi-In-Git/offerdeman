package com.offerdeman.controller;

import com.offerdeman.dto.IaRequestDTO;
import com.offerdeman.dto.IaResponseDTO;
import com.offerdeman.model.User;
import com.offerdeman.security.LimitadorDeTentativas;
import com.offerdeman.service.IaService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import jakarta.validation.Valid;
import java.time.Duration;

@RestController
@RequestMapping("/api/ia")
@RequiredArgsConstructor
public class IaController {

    // Cada chamada pode ir para a API paga da Anthropic: limite por pessoa para ninguém gastar os créditos
    static final int MAXIMO_GERACOES_POR_HORA = 20;

    private final IaService iaService;
    private final LimitadorDeTentativas limitador;

    @PostMapping("/descricao-prestador")
    public ResponseEntity<IaResponseDTO> descricaoPrestador(@RequestBody @Valid IaRequestDTO dto,
                                                            @AuthenticationPrincipal User authenticatedUser) {
        limitar(authenticatedUser);
        return ResponseEntity.ok(iaService.descricaoPrestador(dto));
    }

    @PostMapping("/descricao-pedido")
    public ResponseEntity<IaResponseDTO> descricaoPedido(@RequestBody @Valid IaRequestDTO dto,
                                                         @AuthenticationPrincipal User authenticatedUser) {
        limitar(authenticatedUser);
        return ResponseEntity.ok(iaService.descricaoPedido(dto));
    }

    private void limitar(User user) {
        limitador.consumir("ia", user.getId().toString(), MAXIMO_GERACOES_POR_HORA, Duration.ofHours(1));
    }
}
