package com.offerdeman.controller;

import com.offerdeman.dto.AuthResponseDTO;
import com.offerdeman.dto.LoginRequestDTO;
import com.offerdeman.dto.RegisterRequestDTO;
import com.offerdeman.dto.UserResponseDTO;
import com.offerdeman.exception.NaoAutenticadoException;
import com.offerdeman.model.User;
import com.offerdeman.security.DadosDoAcesso;
import com.offerdeman.security.LeitorDeAcesso;
import com.offerdeman.security.LimitadorDeTentativas;
import com.offerdeman.service.AuthService;
import com.offerdeman.service.SessaoService;
import com.offerdeman.service.UserService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.Duration;
import java.util.UUID;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    // Contas novas por IP (contra robôs criando contas em massa)
    static final int MAXIMO_CADASTROS_POR_HORA = 10;
    // Tentativas de login por IP por minuto, certas ou erradas (freia robôs antes mesmo do bloqueio por erros)
    static final int MAXIMO_LOGINS_POR_MINUTO = 20;

    private final AuthService authService;
    private final UserService userService;
    private final LimitadorDeTentativas limitador;
    private final SessaoService sessaoService;
    private final LeitorDeAcesso leitorDeAcesso;

    @PostMapping("/register")
    public ResponseEntity<AuthResponseDTO> register(@RequestBody @Valid RegisterRequestDTO dto,
                                                    HttpServletRequest request) {
        limitador.consumir("cadastro", request.getRemoteAddr(), MAXIMO_CADASTROS_POR_HORA, Duration.ofHours(1));
        DadosDoAcesso acesso = leitorDeAcesso.ler(request);
        AuthResponseDTO resposta = authService.register(dto, acesso);
        return ResponseEntity.status(HttpStatus.CREATED)
            .header(HttpHeaders.SET_COOKIE, leitorDeAcesso.cookieDoAparelho(acesso.aparelhoId(), request).toString())
            .body(resposta);
    }

    // O IP vem de request.getRemoteAddr(). Atrás do proxy do Render, o perfil prod liga
    // server.forward-headers-strategy=native, que troca esse valor pelo IP real do visitante.
    @PostMapping("/login")
    public ResponseEntity<AuthResponseDTO> login(@RequestBody @Valid LoginRequestDTO dto,
                                                 HttpServletRequest request) {
        String ip = request.getRemoteAddr();
        limitador.consumir("login", ip, MAXIMO_LOGINS_POR_MINUTO, Duration.ofMinutes(1));
        DadosDoAcesso acesso = leitorDeAcesso.ler(request);
        AuthResponseDTO resposta = authService.login(dto, ip, acesso);
        return ResponseEntity.ok()
            .header(HttpHeaders.SET_COOKIE, leitorDeAcesso.cookieDoAparelho(acesso.aparelhoId(), request).toString())
            .body(resposta);
    }

    /** "Sair": encerra a sessão no servidor. Sem um login válido não há o que encerrar, e também responde 204. */
    @PostMapping("/logout")
    public ResponseEntity<Void> logout(
            @AuthenticationPrincipal User user,
            @RequestAttribute(name = SessaoService.SESSAO_ATUAL, required = false) UUID sessaoAtual) {
        if (user != null) sessaoService.sair(sessaoAtual, user);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/me")
    public ResponseEntity<UserResponseDTO> me(@AuthenticationPrincipal User user) {
        // /api/auth/** é público no SecurityConfig, então sem token o principal chega nulo
        if (user == null) throw new NaoAutenticadoException();
        return ResponseEntity.ok(userService.toResponseDTO(user));
    }
}
