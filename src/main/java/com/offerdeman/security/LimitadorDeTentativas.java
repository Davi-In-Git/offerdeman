package com.offerdeman.security;

import com.offerdeman.exception.MuitasTentativasException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * "Firewall" básico contra força bruta e abuso, em memória (vale para um servidor só; zera ao reiniciar).
 *
 * <p><b>Login</b>: depois de {@link #MAX_ERROS_LOGIN_POR_EMAIL} senhas erradas para o mesmo e-mail, esse e-mail
 * fica bloqueado por 15 min; cada novo bloqueio seguido dobra o tempo (15, 30, 60 min... até 24 h). O mesmo vale
 * para o IP que erra muitas vezes, mesmo trocando de e-mail ({@link #MAX_ERROS_LOGIN_POR_IP}). Um login certo
 * zera o contador do e-mail. Enquanto bloqueado, nem a senha certa entra (senão o bloqueio não protegeria nada).
 *
 * <p><b>Outras ações</b> (cadastro, IA, upload, mensagens): {@link #consumir} conta quantas vezes cada pessoa/IP
 * fez a ação na janela e recusa com HTTP 429 quando passa do limite.
 */
@Slf4j
@Component
public class LimitadorDeTentativas {

    public static final int MAX_ERROS_LOGIN_POR_EMAIL = 5;
    public static final int MAX_ERROS_LOGIN_POR_IP = 20;
    static final Duration JANELA_LOGIN = Duration.ofMinutes(15);
    static final Duration BLOQUEIO_INICIAL = Duration.ofMinutes(15);
    static final Duration BLOQUEIO_MAXIMO = Duration.ofHours(24);
    // Teto de memória: passou disso, limpa o que já venceu; se ainda estiver cheio, deixa de contar chaves novas
    static final int MAXIMO_REGISTROS = 100_000;

    private final Map<String, Registro> registros = new ConcurrentHashMap<>();
    private final Clock clock;

    public LimitadorDeTentativas() {
        this(Clock.systemUTC());
    }

    LimitadorDeTentativas(Clock clock) {
        this.clock = clock;
    }

    // ------------------------------------------------------------------ login

    /** Recusa (429) se o e-mail ou o IP estiver bloqueado. Chamar antes de conferir a senha. */
    public void verificarLogin(String email, String ip) {
        Instant agora = clock.instant();
        verificarBloqueio(chave("login-email", normalizar(email)), agora);
        verificarBloqueio(chave("login-ip", ip), agora);
    }

    /** Conta um erro de senha; ao chegar no limite, bloqueia (e o próximo verificarLogin recusa). */
    public void registrarFalhaLogin(String email, String ip) {
        Instant agora = clock.instant();
        registrarFalha(chave("login-email", normalizar(email)), MAX_ERROS_LOGIN_POR_EMAIL, agora);
        registrarFalha(chave("login-ip", ip), MAX_ERROS_LOGIN_POR_IP, agora);
        log.warn("Login recusado: e-mail {} a partir do IP {}", mascararEmail(email), ip);
    }

    /** Login certo: zera os erros daquele e-mail (os do IP continuam, para não "lavar" um ataque). */
    public void registrarSucessoLogin(String email) {
        registros.remove(chave("login-email", normalizar(email)));
    }

    // ------------------------------------------------------------------ limite por ação

    /**
     * Conta uma ação de "quem" (id do usuário ou IP) e recusa com 429 se já passou de "maximo" na janela.
     * Ex.: consumir("ia", userId, 20, Duration.ofHours(1)) = até 20 gerações de texto por hora.
     */
    public void consumir(String acao, String quem, int maximo, Duration janela) {
        Instant agora = clock.instant();
        Registro r = obter(chave(acao, quem), agora);
        if (r == null) return;
        synchronized (r) {
            r.janela = janela;
            r.renovarJanela(agora, janela);
            if (r.contagem >= maximo) {
                long segundos = Math.max(1, Duration.between(agora, r.inicioJanela.plus(janela)).getSeconds());
                throw new MuitasTentativasException(
                    "Você fez isso muitas vezes em pouco tempo. Tente de novo em " + textoTempo(segundos) + ".",
                    segundos);
            }
            r.contagem++;
        }
    }

    // ------------------------------------------------------------------ interno

    private void verificarBloqueio(String chave, Instant agora) {
        Registro r = registros.get(chave);
        if (r == null) return;
        synchronized (r) {
            if (r.bloqueadoAte != null && r.bloqueadoAte.isAfter(agora)) {
                long segundos = Math.max(1, Duration.between(agora, r.bloqueadoAte).getSeconds());
                throw new MuitasTentativasException(
                    "Muitas tentativas de login erradas. Por segurança, espere " + textoTempo(segundos)
                        + " e tente de novo.", segundos);
            }
        }
    }

    private void registrarFalha(String chave, int maximo, Instant agora) {
        Registro r = obter(chave, agora);
        if (r == null) return;
        synchronized (r) {
            if (r.bloqueadoAte != null && !r.bloqueadoAte.isAfter(agora)) {
                // O bloqueio anterior acabou: recomeça a contagem, mas lembra quantos bloqueios já teve
                r.bloqueadoAte = null;
                r.contagem = 0;
                r.inicioJanela = agora;
            }
            r.renovarJanela(agora, JANELA_LOGIN);
            r.contagem++;
            if (r.contagem >= maximo) {
                Duration duracao = BLOQUEIO_INICIAL.multipliedBy(1L << Math.min(r.bloqueios, 10));
                if (duracao.compareTo(BLOQUEIO_MAXIMO) > 0) duracao = BLOQUEIO_MAXIMO;
                r.bloqueadoAte = agora.plus(duracao);
                r.bloqueios++;
                log.warn("Bloqueio de login ({}): {} erros, liberado em {} min", chave.startsWith("login-ip")
                    ? "IP" : "e-mail", r.contagem, duracao.toMinutes());
            }
        }
    }

    private Registro obter(String chave, Instant agora) {
        Registro r = registros.get(chave);
        if (r != null) return r;
        if (registros.size() >= MAXIMO_REGISTROS) {
            limparVencidos();
            if (registros.size() >= MAXIMO_REGISTROS) {
                log.warn("Limitador de tentativas cheio ({} registros): chave nova não será contada", registros.size());
                return null;
            }
        }
        return registros.computeIfAbsent(chave, k -> new Registro(agora));
    }

    /** Apaga o que não serve mais (janela vencida e sem bloqueio ativo). Roda sozinho a cada 10 min. */
    @Scheduled(fixedDelay = 600_000, initialDelay = 600_000)
    public void limparVencidos() {
        Instant agora = clock.instant();
        // Guarda por 24 h quem já foi bloqueado, para o próximo bloqueio seguido ser mais longo
        registros.entrySet().removeIf(e -> {
            Registro r = e.getValue();
            synchronized (r) {
                boolean bloqueado = r.bloqueadoAte != null && r.bloqueadoAte.isAfter(agora);
                Instant ultimo = r.bloqueadoAte != null && r.bloqueadoAte.isAfter(r.inicioJanela)
                    ? r.bloqueadoAte : r.inicioJanela;
                Duration guardar = r.bloqueios > 0 ? BLOQUEIO_MAXIMO
                    : (r.janela != null && r.janela.compareTo(Duration.ofHours(1)) > 0 ? r.janela : Duration.ofHours(1));
                return !bloqueado && ultimo.plus(guardar).isBefore(agora);
            }
        });
    }

    int tamanho() {
        return registros.size();
    }

    private static String chave(String tipo, String valor) {
        return tipo + ":" + (valor == null ? "?" : valor);
    }

    private static String normalizar(String email) {
        return email == null ? "" : email.trim().toLowerCase();
    }

    static String mascararEmail(String email) {
        if (email == null) return "?";
        String e = email.trim();
        int arroba = e.indexOf('@');
        if (arroba <= 0) return "***";
        return e.charAt(0) + "***" + e.substring(arroba);
    }

    private static String textoTempo(long segundos) {
        if (segundos < 60) return segundos + (segundos == 1 ? " segundo" : " segundos");
        long minutos = (segundos + 59) / 60;
        if (minutos < 60) return minutos + (minutos == 1 ? " minuto" : " minutos");
        long horas = (minutos + 59) / 60;
        return horas + (horas == 1 ? " hora" : " horas");
    }

    private static final class Registro {
        Instant inicioJanela;
        Duration janela;
        int contagem;
        Instant bloqueadoAte;
        int bloqueios;

        Registro(Instant agora) {
            this.inicioJanela = agora;
        }

        void renovarJanela(Instant agora, Duration janela) {
            if (bloqueadoAte == null && !inicioJanela.plus(janela).isAfter(agora)) {
                inicioJanela = agora;
                contagem = 0;
            }
        }
    }
}
