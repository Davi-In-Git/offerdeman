package com.offerdeman.controller;

import com.offerdeman.dto.ReviewRequestDTO;
import com.offerdeman.dto.ReviewResponseDTO;
import com.offerdeman.model.User;
import com.offerdeman.service.ReviewService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import jakarta.validation.Valid;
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

    @PostMapping
    public ResponseEntity<ReviewResponseDTO> criar(@PathVariable UUID prestadorId,
                                                   @RequestBody @Valid ReviewRequestDTO dto,
                                                   @AuthenticationPrincipal User authenticatedUser) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(reviewService.criar(prestadorId, dto, authenticatedUser));
    }
}
