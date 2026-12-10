package com.offerdeman.controller;

import com.offerdeman.dto.UnidadePrecoResponseDTO;
import com.offerdeman.model.Prestador;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/unidades-preco")
public class UnidadePrecoController {

    // Formas de cobrar o preço de referência (por hora, diária...). As telas preenchem o seletor a partir daqui.
    @GetMapping
    public ResponseEntity<List<UnidadePrecoResponseDTO>> listar() {
        List<UnidadePrecoResponseDTO> unidades = Arrays.stream(Prestador.UnidadePreco.values())
            .map(u -> UnidadePrecoResponseDTO.builder().value(u.name()).label(u.getLabel()).build())
            .collect(Collectors.toList());
        return ResponseEntity.ok(unidades);
    }
}
