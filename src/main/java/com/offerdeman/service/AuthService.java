package com.offerdeman.service;

import com.offerdeman.dto.AuthResponseDTO;
import com.offerdeman.dto.LoginRequestDTO;
import com.offerdeman.dto.RegisterRequestDTO;
import com.offerdeman.exception.BusinessException;
import com.offerdeman.model.Prestador;
import com.offerdeman.model.User;
import com.offerdeman.repository.PrestadorRepository;
import com.offerdeman.repository.UserRepository;
import com.offerdeman.security.DadosDoAcesso;
import com.offerdeman.security.LimitadorDeTentativas;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import jakarta.annotation.PostConstruct;
import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserRepository userRepository;
    private final PrestadorRepository prestadorRepository;
    private final SessaoService sessaoService;
    private final PasswordEncoder passwordEncoder;
    private final LimitadorDeTentativas limitador;
    private final CadastroService cadastroService;
    private final AdminAuditService adminAuditService;

    // Hash de uma senha qualquer, usado quando o e-mail não existe: assim o login demora o mesmo tempo com
    // ou sem conta, e ninguém descobre quais e-mails estão cadastrados medindo a resposta.
    private String hashFalso;

    public AuthResponseDTO register(RegisterRequestDTO dto) {
        return register(dto, DadosDoAcesso.desconhecido());
    }

    @Transactional
    public AuthResponseDTO register(RegisterRequestDTO dto, DadosDoAcesso acesso) {
        String email = normalizarEmail(dto.getEmail());
        if (userRepository.existsByEmailIgnoreCase(email)) {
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
            .name(dto.getName().trim())
            .email(email)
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

        String token = sessaoService.abrir(user, acesso);

        return toAuthResponse(token, user);
    }

    /**
     * Login com o "firewall" de tentativas: e-mail ou IP bloqueado é recusado com 429 antes de olhar a senha;
     * cada senha errada conta (5 erros no mesmo e-mail = bloqueio de 15 min, que dobra se repetir).
     */
    public AuthResponseDTO login(LoginRequestDTO dto, String ip) {
        return login(dto, ip, DadosDoAcesso.desconhecido());
    }

    public AuthResponseDTO login(LoginRequestDTO dto, String ip, DadosDoAcesso acesso) {
        String email = normalizarEmail(dto.getEmail());
        limitador.verificarLogin(email, ip);

        // Contas antigas podem ter sido gravadas com maiúsculas: tenta como digitado e depois em minúsculas
        Optional<User> userOpt = userRepository.findByEmail(dto.getEmail().trim());
        if (userOpt.isEmpty()) userOpt = userRepository.findByEmail(email);

        boolean senhaCerta;
        if (userOpt.isPresent()) {
            senhaCerta = passwordEncoder.matches(dto.getPassword(), userOpt.get().getPassword());
        } else {
            passwordEncoder.matches(dto.getPassword(), hashFalso); // só para gastar o mesmo tempo
            senhaCerta = false;
        }
        if (!senhaCerta) {
            limitador.registrarFalhaLogin(email, ip);
            throw new BusinessException("Email ou senha inválidos");
        }

        User user = userOpt.get();
        if (user.estaSuspenso(AntiFuroRegras.agora())) {
            throw SuspensaoRegras.criarExcecao(user, AntiFuroRegras.agora());
        }
        if (!user.isActive()) {
            throw new BusinessException("Usuário inativo");
        }

        limitador.registrarSucessoLogin(email);
        if (user.getRole() == User.Role.ROLE_ADMIN) {
            adminAuditService.registrar(user, "LOGIN_ADMIN", "SISTEMA", user.getId().toString(),
                "Login administrativo realizado com sucesso", ip, acesso.userAgent());
        }
        String token = sessaoService.abrir(user, acesso);

        return toAuthResponse(token, user);
    }

    @PostConstruct
    void prepararHashFalso() {
        hashFalso = passwordEncoder.encode("senha-que-ninguem-usa-" + System.nanoTime());
    }

    static String normalizarEmail(String email) {
        return email == null ? "" : email.trim().toLowerCase();
    }

    private AuthResponseDTO toAuthResponse(String token, User user) {
        List<String> pendencias = cadastroService.pendencias(user);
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
            .cadastroCompleto(pendencias.isEmpty())
            .pendencias(pendencias)
            .build();
    }
}
