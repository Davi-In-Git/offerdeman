package com.offerdeman.security;

import com.offerdeman.model.User;
import com.offerdeman.repository.UserRepository;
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
import java.util.Collections;
import java.util.UUID;

@Component
@RequiredArgsConstructor
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final JwtService jwtService;
    private final UserRepository userRepository;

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

        userRepository.findById(userId).ifPresent(user -> {
            // Conta desativada não usa mais tokens antigos
            if (!user.isActive()) return;
            // Senha/e-mail trocados depois que o token foi emitido: esse login (talvez roubado) caiu.
            // O iat do JWT é em segundos, então compara também em segundos.
            if (user.getSenhaAlteradaEm() != null && (emitidoEm == null
                    || emitidoEm.getEpochSecond() < user.getSenhaAlteradaEm().getEpochSecond())) {
                return;
            }
            UsernamePasswordAuthenticationToken authentication =
                new UsernamePasswordAuthenticationToken(user, null,
                    Collections.singletonList(new SimpleGrantedAuthority(user.getRole().name())));
            SecurityContextHolder.getContext().setAuthentication(authentication);
        });

        filterChain.doFilter(request, response);
    }
}
