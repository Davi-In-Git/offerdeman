package com.offerdeman.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.offerdeman.model.User;
import com.offerdeman.repository.UserRepository;
import com.offerdeman.service.AntiFuroRegras;
import com.offerdeman.service.SessaoService;
import com.offerdeman.service.SuspensaoRegras;
import lombok.RequiredArgsConstructor;
import org.springframework.lang.NonNull;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.Optional;
import java.util.UUID;

@Component
@RequiredArgsConstructor
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final JwtService jwtService;
    private final UserRepository userRepository;
    private final ObjectMapper objectMapper;
    private final SessaoService sessaoService;
    private final LeitorDeAcesso leitorDeAcesso;

    @Override
    protected void doFilterInternal(
            @NonNull HttpServletRequest request,
            @NonNull HttpServletResponse response,
            @NonNull FilterChain filterChain
    ) throws ServletException, IOException {
        String authHeader = request.getHeader("Authorization");

        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            filterChain.doFilter(request, response);
            return;
        }

        String token = authHeader.substring(7);

        if (!jwtService.isTokenValid(token)) {
            filterChain.doFilter(request, response);
            return;
        }

        UUID userId;
        try {
            userId = UUID.fromString(jwtService.extractUserId(token));
        } catch (IllegalArgumentException | NullPointerException e) {
            filterChain.doFilter(request, response);
            return;
        }
        Instant emitidoEm = jwtService.extractEmitidoEm(token);

        Optional<User> opt = userRepository.findById(userId);
        if (opt.isPresent()) {
            User user = opt.get();
            LocalDateTime agora = AntiFuroRegras.agora();
            // Conta suspensa: bloqueia imediatamente qualquer requisição autenticada com motivo + previsão
            if (user.estaSuspenso(agora)) {
                response.setStatus(HttpServletResponse.SC_FORBIDDEN);
                response.setContentType("application/json;charset=UTF-8");
                objectMapper.writeValue(response.getWriter(), SuspensaoRegras.corpoRespostaHttp(user, agora));
                return;
            }
            // Conta desativada não usa mais tokens antigos
            if (!user.isActive()) {
                filterChain.doFilter(request, response);
                return;
            }
            // Senha/e-mail trocados depois que o token foi emitido: esse login (talvez roubado) caiu.
            // O iat do JWT é em segundos, então compara também em segundos.
            if (user.getSenhaAlteradaEm() != null && (emitidoEm == null
                    || emitidoEm.getEpochSecond() < user.getSenhaAlteradaEm().getEpochSecond())) {
                filterChain.doFilter(request, response);
                return;
            }
            // Sessão encerrada em "Meus dispositivos" ou no "Sair". Tokens emitidos antes dessa tela não têm sessão:
            // continuam valendo até vencer (24 h), para a atualização do site não deslogar ninguém.
            UUID sessaoId = jwtService.extractSessaoId(token);
            if (sessaoId != null) {
                if (!sessaoService.registrarAcesso(sessaoId, user, leitorDeAcesso.localizacao(request))) {
                    filterChain.doFilter(request, response);
                    return;
                }
                request.setAttribute(SessaoService.SESSAO_ATUAL, sessaoId);
            }
            UsernamePasswordAuthenticationToken authentication =
                new UsernamePasswordAuthenticationToken(user, null,
                    Collections.singletonList(new SimpleGrantedAuthority(user.getRole().name())));
            SecurityContextHolder.getContext().setAuthentication(authentication);
        }

        filterChain.doFilter(request, response);
    }
}
