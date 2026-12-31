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
    private final CadastroService cadastroService;
    private final SessaoService sessaoService;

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

        if (dto.getName() != null) {
            if (dto.getName().isBlank()) throw new BusinessException("Informe o seu nome");
            user.setName(dto.getName().trim());
        }

        // Trocar e-mail ou senha exige a senha atual: sem isso, quem pegasse um token (ou um celular
        // desbloqueado) trocava a senha e tomava a conta de vez.
        String novoEmail = dto.getEmail() == null ? null : dto.getEmail().trim().toLowerCase();
        boolean mudaEmail = novoEmail != null && !novoEmail.equalsIgnoreCase(user.getEmail());
        boolean mudaSenha = dto.getPassword() != null && !dto.getPassword().isBlank();
        if (mudaEmail || mudaSenha) {
            if (dto.getSenhaAtual() == null || !passwordEncoder.matches(dto.getSenhaAtual(), user.getPassword())) {
                throw new BusinessException("Para trocar o e-mail ou a senha, informe a sua senha atual correta");
            }
            if (mudaEmail) {
                if (userRepository.existsByEmailIgnoreCase(novoEmail)) {
                    throw new BusinessException("Email já cadastrado");
                }
                user.setEmail(novoEmail);
            }
            if (mudaSenha) {
                user.setPassword(passwordEncoder.encode(dto.getPassword()));
            }
            // Derruba as sessões abertas em outros aparelhos (o JwtAuthenticationFilter recusa tokens antigos)
            user.setSenhaAlteradaEm(java.time.Instant.now());
        }
        if (dto.getFotoPerfil() != null) {
            user.setFotoPerfil(dto.getFotoPerfil());
        }
        if (dto.getCep() != null) {
            user.setCep(CadastroService.normalizarCep(dto.getCep()));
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
        sessaoService.apagarDoUsuario(user);
        userRepository.delete(user);
    }

    public User findUserById(UUID id) {
        return userRepository.findById(id)
            .orElseThrow(() -> new ResourceNotFoundException("Usuário", "id", id));
    }

    public UserResponseDTO toResponseDTO(User user) {
        List<String> pendencias = cadastroService.pendencias(user);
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
            .cadastroCompleto(pendencias.isEmpty())
            .pendencias(pendencias)
            .build();
    }
}
