package com.offerdeman.config;

import com.offerdeman.security.JwtAuthenticationFilter;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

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
        if (h2ConsoleLigado) {
            http.authorizeRequests().antMatchers("/h2-console/**").permitAll();
        }
        http
            .csrf().disable()
            .sessionManagement().sessionCreationPolicy(SessionCreationPolicy.STATELESS)
            .and()
            .authorizeRequests()
            .antMatchers("/api/auth/**").permitAll()
            .antMatchers(HttpMethod.GET, "/api/prestadores", "/api/prestadores/{id}", "/api/prestadores/{id}/avaliacoes").permitAll()
            .antMatchers(HttpMethod.GET, "/api/prestadores/*/disponibilidade").permitAll()
            .antMatchers(HttpMethod.GET, "/api/prestadores/*/dias-disponiveis").permitAll()
            .antMatchers(HttpMethod.GET, "/api/categorias/**").permitAll()
            .antMatchers(HttpMethod.GET, "/api/regioes", "/api/unidades-preco").permitAll()
            .antMatchers("/", "/index.html", "/css/**", "/js/**", "/pages/**", "/uploads/**").permitAll()
            .anyRequest().authenticated()
            .and()
            .headers().frameOptions(frame -> {
                // Só o console do banco precisa aparecer dentro de um quadro do próprio site
                if (h2ConsoleLigado) frame.sameOrigin(); else frame.deny();
            })
            .and()
            .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
