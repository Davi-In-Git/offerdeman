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

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

@Service
@RequiredArgsConstructor
public class AuthService {

    private static final int MAX_TENTATIVAS_LOGIN = 5;
    private static final Duration DURACAO_BLOQUEIO = Duration.ofMinutes(15);

    private final UserRepository userRepository;
    private final PrestadorRepository prestadorRepository;
    private final JwtService jwtService;
    private final PasswordEncoder passwordEncoder;

    private final Map<String, TentativasLogin> tentativasPorEmail = new ConcurrentHashMap<>();

    @Transactional
    public AuthResponseDTO register(RegisterRequestDTO dto) {
        if (userRepository.existsByEmail(dto.getEmail())) {
            throw new BusinessException("Email já cadastrado");
        }

        User.Role role = "prestador".equalsIgnoreCase(dto.getRole())
            ? User.Role.PRESTADOR
            : User.Role.CONSUMIDOR;

        // Clientes informam onde moram já no cadastro (a busca usa isso para mostrar só quem atende
        // o local deles). Prestadores escolhem onde atendem depois, ao completar o cadastro.
        Prestador.RegiaoAtendimento regiao = null;
        if (role == User.Role.CONSUMIDOR) {
            if (dto.getRegiao() == null || dto.getRegiao().isBlank()) {
                throw new BusinessException("Informe onde você mora");
            }
            regiao = Prestador.RegiaoAtendimento.deNome(dto.getRegiao());
            if (regiao == null) {
                throw new BusinessException("Local inválido: " + dto.getRegiao());
            }
        }

        User user = User.builder()
            .name(dto.getName())
            .email(dto.getEmail())
            .password(passwordEncoder.encode(dto.getPassword()))
            .role(role)
            .regiao(regiao)
            .active(true)
            .build();

        user = userRepository.save(user);

        if (role == User.Role.PRESTADOR) {
            Prestador prestador = Prestador.builder()
                .usuario(user)
                .ativo(true)
                .build();
            prestadorRepository.save(prestador);
        }

        String token = jwtService.generateToken(user.getId().toString(), user.getRole().name());

        return toAuthResponse(token, user);
    }

    public AuthResponseDTO login(LoginRequestDTO dto) {
        String email = dto.getEmail().toLowerCase();
        verificarBloqueio(email);

        Optional<User> userOpt = userRepository.findByEmail(dto.getEmail());
        if (userOpt.isEmpty() || !passwordEncoder.matches(dto.getPassword(), userOpt.get().getPassword())) {
            registrarTentativaFalha(email);
            throw new BusinessException("Email ou senha inválidos");
        }

        User user = userOpt.get();
        if (!user.isActive()) {
            throw new BusinessException("Usuário inativo");
        }

        tentativasPorEmail.remove(email);
        String token = jwtService.generateToken(user.getId().toString(), user.getRole().name());

        return toAuthResponse(token, user);
    }

    private void verificarBloqueio(String email) {
        TentativasLogin tentativas = tentativasPorEmail.get(email);
        if (tentativas != null && tentativas.bloqueadoAte != null
                && tentativas.bloqueadoAte.isAfter(LocalDateTime.now())) {
            throw new BusinessException("Muitas tentativas de login. Tente novamente mais tarde.");
        }
    }

    private void registrarTentativaFalha(String email) {
        TentativasLogin tentativas = tentativasPorEmail.computeIfAbsent(email, k -> new TentativasLogin());
        tentativas.quantidade++;
        if (tentativas.quantidade >= MAX_TENTATIVAS_LOGIN) {
            tentativas.bloqueadoAte = LocalDateTime.now().plus(DURACAO_BLOQUEIO);
        }
    }

    private static class TentativasLogin {
        int quantidade = 0;
        LocalDateTime bloqueadoAte;
    }

    private AuthResponseDTO toAuthResponse(String token, User user) {
        return AuthResponseDTO.builder()
            .token(token)
            .id(user.getId())
            .name(user.getName())
            .email(user.getEmail())
            .role(user.getRole().getDisplayName())
            .fotoPerfil(user.getFotoPerfil())
            .cep(user.getCep())
            .regiao(user.getRegiao() != null ? user.getRegiao().name() : null)
            .regiaoLabel(user.getRegiao() != null ? user.getRegiao().getLabel() : null)
            .build();
    }
}
