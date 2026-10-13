package com.offerdeman.controller;

import com.offerdeman.dto.IaRequestDTO;
import com.offerdeman.dto.IaResponseDTO;
import com.offerdeman.service.IaService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/ia")
@RequiredArgsConstructor
public class IaController {

    private final IaService iaService;

    @PostMapping("/descricao-prestador")
    public ResponseEntity<IaResponseDTO> descricaoPrestador(@RequestBody IaRequestDTO dto) {
        return ResponseEntity.ok(iaService.descricaoPrestador(dto));
    }

    @PostMapping("/descricao-pedido")
    public ResponseEntity<IaResponseDTO> descricaoPedido(@RequestBody IaRequestDTO dto) {
        return ResponseEntity.ok(iaService.descricaoPedido(dto));
    }
}
