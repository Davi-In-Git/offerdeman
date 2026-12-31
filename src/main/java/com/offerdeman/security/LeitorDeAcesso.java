package com.offerdeman.security;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;
import org.springframework.web.util.WebUtils;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.time.Duration;
import java.util.Arrays;
import java.util.Locale;
import java.util.UUID;

/** Lê da requisição o que a tela "Meus dispositivos" mostra: navegador, aparelho e localização aproximada. */
@Component
public class LeitorDeAcesso {

    static final String COOKIE_APARELHO = "od_aparelho";
    private static final Locale PT_BR = Locale.of("pt", "BR");

    // Só o país, e só do cabeçalho que o proxy da hospedagem escreve por cima do que o visitante mandar
    // (no Render, CF-IPCountry). Cidade não: o Render não informa, e um "CF-IPCity" recebido seria forjado.
    private final String cabecalhoPais;

    public LeitorDeAcesso(@Value("${app.localizacao.cabecalho-pais:}") String cabecalhoPais) {
        this.cabecalhoPais = cabecalhoPais;
    }

    public DadosDoAcesso ler(HttpServletRequest request) {
        return new DadosDoAcesso(aparelho(request), request.getHeader("User-Agent"), localizacao(request));
    }

    /** País do visitante, "Rede local" quando o site roda no próprio computador, ou null se não dá para saber. */
    public String localizacao(HttpServletRequest request) {
        if (!cabecalhoPais.isBlank()) return nomeDoPais(request.getHeader(cabecalhoPais));
        try {
            InetAddress ip = InetAddress.getByName(request.getRemoteAddr()); // já é um IP: não consulta DNS
            return ip.isLoopbackAddress() || ip.isSiteLocalAddress() ? "Rede local" : null;
        } catch (UnknownHostException e) {
            return null;
        }
    }

    /**
     * Cookie que só diz "é o mesmo navegador de antes", para não repetir o aparelho na lista a cada login.
     * Não dá acesso a nada: quem autentica continua sendo o token.
     */
    public ResponseCookie cookieDoAparelho(UUID aparelhoId, HttpServletRequest request) {
        return ResponseCookie.from(COOKIE_APARELHO, aparelhoId.toString())
            .httpOnly(true).secure(request.isSecure()).sameSite("Lax")
            .path("/api/auth").maxAge(Duration.ofDays(365)).build();
    }

    private static UUID aparelho(HttpServletRequest request) {
        Cookie cookie = WebUtils.getCookie(request, COOKIE_APARELHO);
        if (cookie != null) {
            try {
                return UUID.fromString(cookie.getValue());
            } catch (IllegalArgumentException e) { /* cookie mexido: trata como aparelho novo */ }
        }
        return UUID.randomUUID();
    }

    // Códigos especiais do Cloudflare (XX = desconhecido, T1 = rede Tor) não são países
    private static String nomeDoPais(String codigo) {
        if (codigo == null || !Arrays.asList(Locale.getISOCountries()).contains(codigo)) return null;
        return Locale.of("", codigo).getDisplayCountry(PT_BR);
    }
}
