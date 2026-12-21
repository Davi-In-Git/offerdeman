package com.offerdeman.controller;

import com.offerdeman.dto.AuthResponseDTO;
import com.offerdeman.dto.LoginRequestDTO;
import com.offerdeman.dto.RegisterRequestDTO;
import com.offerdeman.dto.UserResponseDTO;
import com.offerdeman.exception.NaoAutenticadoException;
import com.offerdeman.model.User;
import com.offerdeman.security.LimitadorDeTentativas;
import com.offerdeman.service.AuthService;
import com.offerdeman.service.UserService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.Duration;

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

    @PostMapping("/register")
    public ResponseEntity<AuthResponseDTO> register(@RequestBody @Valid RegisterRequestDTO dto,
                                                    HttpServletRequest request) {
        limitador.consumir("cadastro", request.getRemoteAddr(), MAXIMO_CADASTROS_POR_HORA, Duration.ofHours(1));
        return ResponseEntity.status(HttpStatus.CREATED).body(authService.register(dto));
    }

    // O IP vem de request.getRemoteAddr(). Atrás do proxy do Render, o perfil prod liga
    // server.forward-headers-strategy=native, que troca esse valor pelo IP real do visitante.
    @PostMapping("/login")
    public ResponseEntity<AuthResponseDTO> login(@RequestBody @Valid LoginRequestDTO dto,
                                                 HttpServletRequest request) {
        String ip = request.getRemoteAddr();
        limitador.consumir("login", ip, MAXIMO_LOGINS_POR_MINUTO, Duration.ofMinutes(1));
        return ResponseEntity.ok(authService.login(dto, ip));
    }

    @GetMapping("/me")
    public ResponseEntity<UserResponseDTO> me(@AuthenticationPrincipal User user) {
        // /api/auth/** é público no SecurityConfig, então sem token o principal chega nulo
        if (user == null) throw new NaoAutenticadoException();
        return ResponseEntity.ok(userService.toResponseDTO(user));
    }
}
