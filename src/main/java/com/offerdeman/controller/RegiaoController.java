package com.offerdeman.controller;

import com.offerdeman.dto.RegiaoResponseDTO;
import com.offerdeman.model.Prestador;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/regioes")
public class RegiaoController {

    // Lista única de locais do DF, na ordem em que o enum os declara (já agrupados por região).
    // Os seletores das telas são preenchidos a partir daqui, em vez de cada página ter sua cópia.
    @GetMapping
    public ResponseEntity<List<RegiaoResponseDTO>> listar() {
        List<RegiaoResponseDTO> regioes = Arrays.stream(Prestador.RegiaoAtendimento.values())
            .map(r -> RegiaoResponseDTO.builder()
                .value(r.name())
                .label(r.getLabel())
                .grupo(r.getGrupo())
                .grupoKey(r.getGrupoKey())
                .build())
            .collect(Collectors.toList());
        return ResponseEntity.ok(regioes);
    }
}
