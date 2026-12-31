package com.offerdeman.config;

import com.offerdeman.security.JwtAuthenticationFilter;
import jakarta.servlet.DispatcherType;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.security.servlet.PathRequest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter;

@Configuration
@EnableWebSecurity
@RequiredArgsConstructor
public class SecurityConfig {

    private final JwtAuthenticationFilter jwtAuthenticationFilter;

    // O console do banco só é liberado se foi ligado de propósito (H2_CONSOLE_ENABLED=true, uso local).
    @Value("${spring.h2.console.enabled:false}")
    private boolean h2ConsoleLigado;

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
            .cors(Customizer.withDefaults())
            .csrf(AbstractHttpConfigurer::disable)
            .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(auth -> {
                // No Spring Security 6 a regra vale também para os "repasses" internos do servidor
                // ("/" -> index.html e a página /error); eles só mostram o que já foi autorizado antes.
                auth.dispatcherTypeMatchers(DispatcherType.FORWARD, DispatcherType.ERROR).permitAll();
                if (h2ConsoleLigado) {
                    auth.requestMatchers(PathRequest.toH2Console()).permitAll();
                }
                auth
                    // Painel Master Admin: somente contas ROLE_ADMIN chegam aos endpoints /api/admin/**
                    .requestMatchers("/api/admin/**").hasAuthority("ROLE_ADMIN")
                    // Rotas "/me" vêm antes das públicas: "/api/prestadores/{id}" e "*/disponibilidade" também
                    // casavam com "me", e sem token o código recebia um usuário nulo (erro 500 em vez de pedir login).
                    .requestMatchers("/api/auth/me").authenticated()
                    .requestMatchers("/api/prestadores/me", "/api/prestadores/me/**").authenticated()
                    .requestMatchers("/api/auth/**").permitAll()
                    .requestMatchers(HttpMethod.GET, "/api/prestadores", "/api/prestadores/disponiveis-hoje", "/api/prestadores/{id}", "/api/prestadores/{id}/avaliacoes").permitAll()
                    .requestMatchers(HttpMethod.GET, "/api/prestadores/*/disponibilidade").permitAll()
                    .requestMatchers(HttpMethod.GET, "/api/prestadores/*/dias-disponiveis").permitAll()
                    .requestMatchers(HttpMethod.GET, "/api/categorias/**").permitAll()
                    .requestMatchers(HttpMethod.GET, "/api/regioes", "/api/unidades-preco", "/api/suporte/tipos").permitAll()
                    .requestMatchers(HttpMethod.POST, "/api/suporte/chamados").permitAll()
                    .requestMatchers("/", "/index.html", "/css/**", "/js/**", "/pages/**", "/uploads/**").permitAll()
                    .anyRequest().authenticated();
            })
            .headers(headers -> headers
                // Só o console do banco precisa aparecer dentro de um quadro do próprio site
                .frameOptions(frame -> {
                    if (h2ConsoleLigado) frame.sameOrigin(); else frame.deny();
                })
                // Não manda o endereço completo da página (com ?id=...) para outros sites
                .referrerPolicy(r -> r.policy(ReferrerPolicyHeaderWriter.ReferrerPolicy.STRICT_ORIGIN_WHEN_CROSS_ORIGIN))
                // Política básica: sem plugins (<object>/<embed>), sem <base> injetado e formulários só para o
                // próprio site. Scripts ainda não são restringidos porque as páginas usam muito script inline.
                .contentSecurityPolicy(csp -> csp.policyDirectives(
                    "object-src 'none'; base-uri 'self'; form-action 'self'; frame-ancestors "
                        + (h2ConsoleLigado ? "'self'" : "'none'"))))
            .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
