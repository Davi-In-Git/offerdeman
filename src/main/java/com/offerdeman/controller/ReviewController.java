package com.offerdeman.controller;

import com.offerdeman.dto.ReviewResponseDTO;
import com.offerdeman.service.ReviewService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/prestadores/{prestadorId}/avaliacoes")
@RequiredArgsConstructor
public class ReviewController {

    private final ReviewService reviewService;

    @GetMapping
    public ResponseEntity<List<ReviewResponseDTO>> listar(@PathVariable UUID prestadorId) {
        return ResponseEntity.ok(reviewService.listarPorPrestador(prestadorId));
    }
}
