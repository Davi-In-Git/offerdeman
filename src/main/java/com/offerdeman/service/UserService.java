package com.offerdeman.service;

import com.offerdeman.dto.UserRequestDTO;
import com.offerdeman.dto.UserResponseDTO;
import com.offerdeman.exception.BusinessException;
import com.offerdeman.exception.ResourceNotFoundException;
import com.offerdeman.model.Prestador;
import com.offerdeman.model.User;
import com.offerdeman.repository.PrestadorRepository;
import com.offerdeman.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class UserService {

    private final UserRepository userRepository;
    private final PrestadorRepository prestadorRepository;
    private final PasswordEncoder passwordEncoder;

    @Transactional(readOnly = true)
    public List<UserResponseDTO> findAll() {
        return userRepository.findAll().stream()
            .map(this::toResponseDTO)
            .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public UserResponseDTO findById(UUID id) {
        return toResponseDTO(findUserById(id));
    }

    @Transactional
    public UserResponseDTO create(UserRequestDTO dto) {
        if (userRepository.existsByEmail(dto.getEmail())) {
            throw new BusinessException("Email já cadastrado");
        }

        User.Role role = "prestador".equalsIgnoreCase(dto.getRole())
            ? User.Role.PRESTADOR
            : User.Role.CONSUMIDOR;

        User user = User.builder()
            .name(dto.getName())
            .email(dto.getEmail())
            .password(passwordEncoder.encode(dto.getPassword()))
            .role(role)
            .active(true)
            .build();

        return toResponseDTO(userRepository.save(user));
    }

    @Transactional
    public UserResponseDTO update(UUID id, UserRequestDTO dto) {
        User user = findUserById(id);

        if (dto.getName() != null) user.setName(dto.getName());
        if (dto.getEmail() != null) {
            if (!user.getEmail().equals(dto.getEmail()) &&
                    userRepository.existsByEmail(dto.getEmail())) {
                throw new BusinessException("Email já cadastrado");
            }
            user.setEmail(dto.getEmail());
        }
        if (dto.getPassword() != null && !dto.getPassword().isBlank()) {
            user.setPassword(passwordEncoder.encode(dto.getPassword()));
        }
        if (dto.getFotoPerfil() != null) {
            user.setFotoPerfil(dto.getFotoPerfil());
        }
        if (dto.getCep() != null) {
            user.setCep(dto.getCep());
        }
        if (dto.getRegiao() != null && !dto.getRegiao().isBlank()) {
            Prestador.RegiaoAtendimento regiao = Prestador.RegiaoAtendimento.deNome(dto.getRegiao());
            if (regiao == null) {
                throw new BusinessException("Local inválido: " + dto.getRegiao());
            }
            user.setRegiao(regiao);
        }

        if (dto.getRole() != null) {
            User.Role novaRole;
            try {
                novaRole = User.Role.valueOf(dto.getRole().toUpperCase());
            } catch (IllegalArgumentException e) {
                throw new BusinessException("Role inválida: " + dto.getRole());
            }

            if (novaRole == User.Role.ROLE_ADMIN) {
                throw new BusinessException("Role inválida: " + dto.getRole());
            }

            if (user.getRole() == User.Role.PRESTADOR && novaRole != User.Role.PRESTADOR) {
                throw new BusinessException("Profissionais não podem alterar sua conta para Cliente");
            }

            if (novaRole == User.Role.PRESTADOR && user.getRole() != User.Role.PRESTADOR) {
                if (!prestadorRepository.existsByUsuario(user)) {
                    Prestador.Categoria cat = null;
                    if (dto.getCategoria() != null) {
                        try {
                            cat = Prestador.Categoria.valueOf(dto.getCategoria().toUpperCase());
                        } catch (IllegalArgumentException ignored) {}
                    }
                    prestadorRepository.save(Prestador.builder()
                        .usuario(user)
                        .categoria(cat)
                        .ativo(true)
                        .build());
                } else {
                    prestadorRepository.findByUsuario(user).ifPresent(p -> {
                        p.setAtivo(true);
                        prestadorRepository.save(p);
                    });
                }
            }
            if (novaRole != user.getRole()) {
                user.setRole(novaRole);
            }
        }

        return toResponseDTO(userRepository.save(user));
    }

    @Transactional
    public void delete(UUID id) {
        User user = findUserById(id);
        userRepository.delete(user);
    }

    public User findUserById(UUID id) {
        return userRepository.findById(id)
            .orElseThrow(() -> new ResourceNotFoundException("Usuário", "id", id));
    }

    public UserResponseDTO toResponseDTO(User user) {
        return UserResponseDTO.builder()
            .id(user.getId())
            .name(user.getName())
            .email(user.getEmail())
            .role(user.getRole().getDisplayName())
            .active(user.isActive())
            .fotoPerfil(user.getFotoPerfil())
            .cep(user.getCep())
            .regiao(user.getRegiao() != null ? user.getRegiao().name() : null)
            .regiaoLabel(user.getRegiao() != null ? user.getRegiao().getLabel() : null)
            .build();
    }
}
