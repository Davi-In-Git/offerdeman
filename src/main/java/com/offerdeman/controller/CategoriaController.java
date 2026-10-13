package com.offerdeman.controller;

import com.offerdeman.dto.CategoriaResponseDTO;
import com.offerdeman.dto.EstimativaPrecoDTO;
import com.offerdeman.model.Prestador;
import com.offerdeman.service.PedidoService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/categorias")
@RequiredArgsConstructor
public class CategoriaController {

    private final PedidoService pedidoService;

    // Lista única de serviços do site, na ordem em que o enum os declara. As telas montam seus
    // seletores, atalhos e a lista "todos os serviços" a partir daqui, em vez de ter cópia própria.
    @GetMapping
    public ResponseEntity<List<CategoriaResponseDTO>> listar() {
        List<CategoriaResponseDTO> categorias = Arrays.stream(Prestador.Categoria.values())
            .map(c -> CategoriaResponseDTO.builder()
                .value(c.name())
                .label(c.getLabel())
                .icone(c.getIcone())
                .destaque(c.isDestaque())
                .build())
            .collect(Collectors.toList());
        return ResponseEntity.ok(categorias);
    }

    @GetMapping("/{categoria}/estimativa-preco")
    public ResponseEntity<EstimativaPrecoDTO> estimativaPreco(
            @PathVariable String categoria,
            @RequestParam(required = false) String regiao) {
        return ResponseEntity.ok(pedidoService.estimarPreco(categoria, regiao));
    }
}
