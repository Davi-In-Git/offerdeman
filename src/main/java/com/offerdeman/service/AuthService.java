package com.offerdeman.service;

import com.offerdeman.dto.AuthResponseDTO;
import com.offerdeman.dto.LoginRequestDTO;
import com.offerdeman.dto.RegisterRequestDTO;
import com.offerdeman.exception.BusinessException;
import com.offerdeman.model.User;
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
    private final JwtService jwtService;
    private final PasswordEncoder passwordEncoder;

    @Transactional
    public AuthResponseDTO register(RegisterRequestDTO dto) {
        if (userRepository.existsByEmail(dto.getEmail())) {
            throw new BusinessException("Email já cadastrado");
        }

        User.Role role = parseRole(dto.getRole());

        User user = User.builder()
            .name(dto.getName())
            .email(dto.getEmail())
            .password(passwordEncoder.encode(dto.getPassword()))
            .role(role)
            .active(true)
            .build();

        user = userRepository.save(user);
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
            .role(user.getRole().name())
            .build();
    }
}
