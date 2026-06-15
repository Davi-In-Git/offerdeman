package com.offerdeman.service;

import com.offerdeman.dto.AuthResponseDTO;
import com.offerdeman.dto.LoginRequestDTO;
import com.offerdeman.dto.RegisterRequestDTO;
import com.offerdeman.exception.BusinessException;
import com.offerdeman.model.Prestador;
import com.offerdeman.model.User;
import com.offerdeman.repository.PrestadorRepository;
import com.offerdeman.repository.UserRepository;
import com.offerdeman.security.JwtService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserRepository userRepository;
    private final PrestadorRepository prestadorRepository;
    private final JwtService jwtService;
    private final PasswordEncoder passwordEncoder;

    @Transactional
    public AuthResponseDTO register(RegisterRequestDTO dto) {
        if (userRepository.existsByEmail(dto.getEmail())) {
            throw new BusinessException("Email já cadastrado");
        }

<<<<<<< HEAD
        User.Role role = parseRole(dto.getRole());
=======
        User.Role role = "prestador".equalsIgnoreCase(dto.getRole())
            ? User.Role.PRESTADOR
            : User.Role.CONSUMIDOR;

        if (role == User.Role.PRESTADOR && (dto.getCategoria() == null || dto.getCategoria().isBlank())) {
            throw new BusinessException("Categoria é obrigatória para prestadores de serviço");
        }
>>>>>>> 6e26839 (programa atualizado 14/06)

        User user = User.builder()
            .name(dto.getName())
            .email(dto.getEmail())
            .password(passwordEncoder.encode(dto.getPassword()))
            .role(role)
            .active(true)
            .build();

        user = userRepository.save(user);

        if (role == User.Role.PRESTADOR) {
            Prestador.Categoria categoria;
            try {
                categoria = Prestador.Categoria.valueOf(dto.getCategoria().toUpperCase());
            } catch (IllegalArgumentException e) {
                throw new BusinessException("Categoria inválida: " + dto.getCategoria());
            }

            Prestador prestador = Prestador.builder()
                .usuario(user)
                .categoria(categoria)
                .ativo(true)
                .build();
            prestadorRepository.save(prestador);
        }

        String token = jwtService.generateToken(user.getId().toString(), user.getRole().name());

        return toAuthResponse(token, user);
    }

    public AuthResponseDTO login(LoginRequestDTO dto) {
        User user = userRepository.findByEmail(dto.getEmail())
            .orElseThrow(() -> new BusinessException("Email ou senha inválidos"));

        if (!passwordEncoder.matches(dto.getPassword(), user.getPassword())) {
            throw new BusinessException("Email ou senha inválidos");
        }

        if (!user.isActive()) {
            throw new BusinessException("Usuário inativo");
        }

        String token = jwtService.generateToken(user.getId().toString(), user.getRole().name());

        return toAuthResponse(token, user);
    }

    private User.Role parseRole(String role) {
        try {
            return User.Role.valueOf("ROLE_" + role.toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new BusinessException("Perfil inválido. Use PRESTADOR ou CONSUMIDOR");
        }
    }

    private AuthResponseDTO toAuthResponse(String token, User user) {
        return AuthResponseDTO.builder()
            .token(token)
            .id(user.getId())
            .name(user.getName())
            .email(user.getEmail())
            .role(user.getRole().getDisplayName())
            .build();
    }
}
