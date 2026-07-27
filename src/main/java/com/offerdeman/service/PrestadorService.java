package com.offerdeman.service;

import com.offerdeman.dto.PrestadorRequestDTO;
import com.offerdeman.dto.PrestadorResponseDTO;
import com.offerdeman.exception.BusinessException;
import com.offerdeman.exception.ResourceNotFoundException;
import com.offerdeman.model.Prestador;
import com.offerdeman.model.Review;
import com.offerdeman.model.User;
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
public class PrestadorService {

    private final PrestadorRepository prestadorRepository;
    private final ReviewRepository reviewRepository;

    @Transactional
    public PrestadorResponseDTO criar(PrestadorRequestDTO dto, User usuario) {
        if (usuario.getRole() != User.Role.PRESTADOR) {
            throw new BusinessException("Apenas usuários com perfil PRESTADOR podem criar um perfil de prestador");
        }
        if (prestadorRepository.existsByUsuario(usuario)) {
            throw new BusinessException("Usuário já possui um perfil de prestador");
        }

        Prestador.Categoria categoria = dto.getCategoria() != null ? parseCategoria(dto.getCategoria()) : null;
        Prestador.RegiaoAtendimento regiao = dto.getRegiaoAtendimento() != null ? parseRegiao(dto.getRegiaoAtendimento()) : null;

        Prestador prestador = Prestador.builder()
            .usuario(usuario)
            .categoria(categoria)
            .regiaoAtendimento(regiao)
            .cep(dto.getCep())
            .logradouro(dto.getLogradouro())
            .descricao(dto.getDescricao())
            .fotoPerfil(dto.getFotoPerfil())
            .ativo(true)
            .build();

        return toResponseDTO(prestadorRepository.save(prestador));
    }

    @Transactional
    public PrestadorResponseDTO atualizar(UUID id, PrestadorRequestDTO dto, User usuario) {
        Prestador prestador = prestadorRepository.findById(id)
            .orElseThrow(() -> new ResourceNotFoundException("Prestador", "id", id));

        if (!prestador.getUsuario().getId().equals(usuario.getId())) {
            throw new BusinessException("Você só pode editar seu próprio perfil de prestador");
        }

        if (dto.getCategoria() != null) prestador.setCategoria(parseCategoria(dto.getCategoria()));
        if (dto.getRegiaoAtendimento() != null) prestador.setRegiaoAtendimento(parseRegiao(dto.getRegiaoAtendimento()));
        if (dto.getCep() != null) prestador.setCep(dto.getCep());
        if (dto.getLogradouro() != null) prestador.setLogradouro(dto.getLogradouro());
        if (dto.getDescricao() != null) prestador.setDescricao(dto.getDescricao());
        prestador.setFotoPerfil(dto.getFotoPerfil());
        if (dto.getAtivo() != null) prestador.setAtivo(dto.getAtivo());

        return toResponseDTO(prestadorRepository.save(prestador));
    }

    @Transactional(readOnly = true)
    public PrestadorResponseDTO buscarPorId(UUID id) {
        Prestador prestador = prestadorRepository.findById(id)
            .orElseThrow(() -> new ResourceNotFoundException("Prestador", "id", id));
        return toResponseDTO(prestador);
    }

    @Transactional(readOnly = true)
    public PrestadorResponseDTO buscarPorUsuario(User usuario) {
        Prestador prestador = prestadorRepository.findByUsuario(usuario)
            .orElseThrow(() -> new ResourceNotFoundException("Perfil de prestador não encontrado para o usuário"));
        return toResponseDTO(prestador);
    }

    @Transactional(readOnly = true)
    public List<PrestadorResponseDTO> listarAtivos(String categoria, String regiaoAtendimento) {
        List<Prestador> prestadores;

        if (categoria != null && regiaoAtendimento != null) {
            Prestador.Categoria cat = parseCategoria(categoria);
            Prestador.RegiaoAtendimento reg = parseRegiao(regiaoAtendimento);
            prestadores = prestadorRepository.findByAtivoTrueAndCategoriaAndRegiaoAtendimento(cat, reg);
        } else if (categoria != null) {
            Prestador.Categoria cat = parseCategoria(categoria);
            prestadores = prestadorRepository.findByAtivoTrueAndCategoria(cat);
        } else if (regiaoAtendimento != null) {
            Prestador.RegiaoAtendimento reg = parseRegiao(regiaoAtendimento);
            prestadores = prestadorRepository.findByAtivoTrueAndRegiaoAtendimento(reg);
        } else {
            prestadores = prestadorRepository.findByAtivoTrue();
        }

        return prestadores.stream()
            .map(this::toResponseDTO)
            .collect(Collectors.toList());
    }

    private Prestador.Categoria parseCategoria(String value) {
        try {
            return Prestador.Categoria.valueOf(value.toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new BusinessException("Categoria inválida: " + value);
        }
    }

    private Prestador.RegiaoAtendimento parseRegiao(String value) {
        try {
            return Prestador.RegiaoAtendimento.valueOf(value.toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new BusinessException("Região de atendimento inválida: " + value);
        }
    }

    public PrestadorResponseDTO toResponseDTO(Prestador prestador) {
        List<Review> reviews = reviewRepository.findByPrestadorOrderByCreatedAtDesc(prestador);
        double media = reviews.stream().mapToInt(Review::getRating).average().orElse(0.0);
        media = Math.round(media * 10.0) / 10.0;

        return PrestadorResponseDTO.builder()
            .id(prestador.getId())
            .usuarioId(prestador.getUsuario().getId())
            .usuarioNome(prestador.getUsuario().getName())
            .usuarioEmail(prestador.getUsuario().getEmail())
            .categoria(prestador.getCategoria() != null ? prestador.getCategoria().name() : null)
            .regiaoAtendimento(prestador.getRegiaoAtendimento() != null ? prestador.getRegiaoAtendimento().name() : null)
            .cep(prestador.getCep())
            .logradouro(prestador.getLogradouro())
            .descricao(prestador.getDescricao())
            .fotoPerfil(prestador.getFotoPerfil())
            .ativo(prestador.isAtivo())
            .mediaAvaliacoes(media)
            .totalAvaliacoes(reviews.size())
            .build();
    }
}
