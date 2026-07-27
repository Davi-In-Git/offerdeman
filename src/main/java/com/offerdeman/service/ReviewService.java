package com.offerdeman.service;

import com.offerdeman.dto.ReviewResponseDTO;
import com.offerdeman.exception.ResourceNotFoundException;
import com.offerdeman.model.Prestador;
import com.offerdeman.repository.PrestadorRepository;
import com.offerdeman.repository.ReviewRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ReviewService {

    private final ReviewRepository reviewRepository;
    private final PrestadorRepository prestadorRepository;

    @Transactional(readOnly = true)
    public List<ReviewResponseDTO> listarPorPrestador(UUID prestadorId) {
        Prestador prestador = prestadorRepository.findById(prestadorId)
            .orElseThrow(() -> new ResourceNotFoundException("Prestador", "id", prestadorId));

        return reviewRepository.findByPrestadorOrderByCreatedAtDesc(prestador).stream()
            .map(r -> ReviewResponseDTO.builder()
                .id(r.getId())
                .clienteNome(r.getCliente().getName())
                .rating(r.getRating())
                .comment(r.getComment())
                .createdAt(r.getCreatedAt())
                .build())
            .collect(Collectors.toList());
    }
}
