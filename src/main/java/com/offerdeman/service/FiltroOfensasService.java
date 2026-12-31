package com.offerdeman.service;

import com.offerdeman.exception.ConteudoOfensivoException;
import org.springframework.stereotype.Service;

import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Filtro anti-palavrão e anti-ofensas em português do Brasil (incluindo abreviações comuns,
 * leetspeak, alongamento de letras e letras separadas por espaços/pontuação).
 *
 * <p>Projetado para bloquear ofensas reais mantendo zero falsos positivos em conversas normais de
 * serviços domésticos (ex.: "atendo no fds", "rola fazer amanhã?", "custo do serviço",
 * "computador", "câmera contra ladrão", "macaco hidráulico", "caixa de gordura", "picareta").
 */
@Service
public class FiltroOfensasService {

    public static final String MSG_CHAT =
        "Essa mensagem não pode ser enviada pois contém termos ofensivos ou inadequados. Mantenha o respeito na conversa.";

    public static final String MSG_GENERICA =
        "Este texto não pode ser enviado pois contém termos ofensivos ou inadequados.";

    private static final Pattern ACENTOS = Pattern.compile("\\p{M}+");
    private static final Pattern LETRAS_REPETIDAS = Pattern.compile("([a-z])\\1{2,}");
    private static final Pattern LETRAS_DUPLAS = Pattern.compile("([a-z])\\1+");
    private static final Pattern TOKEN = Pattern.compile("[a-z0-9@!$*]+");
    private static final Pattern ESPACO_EXTRA = Pattern.compile("\\s+");

    /**
     * Palavras e abreviações brasileiras ofensivas (comparadas por token inteiro normalizado,
     * nunca como substring aleatória de palavras comuns).
     */
    private static final Set<String> TOKENS_PROIBIDOS = Set.of(
        // Abreviações populares de xingamentos
        "fdp", "fdps", "vsf", "vsfd", "vtnc", "vtmnc", "vtnsc", "tnc", "pqp", "ptqp",
        "krl", "krlh", "krlho", "crl", "crlh", "crlho", "prr", "pnc", "bct", "kct",
        "sfdr", "sfd", "vtc", "fdds", "mrd", "ctm",
        // Palavrões e termos vulgares diretos
        "porra", "pora", "caralho", "carai", "caray", "karalho", "karai", "kacete", "cacete",
        "merda", "bosta", "puta", "puto", "putaria", "putinha", "putao", "putona",
        "buceta", "boceta", "xoxota", "xota", "piroca", "pirok", "pica", "pika", "xereca",
        "cu", "cuzao", "cuzona", "cuzinho", "cuzin", "arrombado", "arrombada", "arombado",
        "foda", "fodase", "foder", "fuder", "fodido", "fudido", "fodida", "fudida",
        "fodendo", "fudendo", "fodeu", "fudeu", "foda-se", "fodasse",
        // Xingamentos pessoais e ofensas graves
        "vagabundo", "vagabunda", "piranha", "vadia", "prostituta", "rapariga",
        "desgracado", "desgracada", "desgraca", "miseravel", "maldito", "maldita",
        "corno", "corna", "cornudo", "otario", "otaria", "babaca", "idiota", "imbecil",
        "escroto", "escrota", "trouxa", "troxa", "trouxao", "paspalho", "palhaco",
        "retardado", "retardada", "mongoloide", "debiloide", "cretino", "cretina",
        "nojento", "nojenta", "verme", "canalha", "safado", "safada", "pilantra",
        "viado", "viadinho", "bicha", "bichinha", "sapatao", "traveco", "boiola",
        "calaboca", "pau-no-cu", "filhadaputa", "filhodaputa", "vaisefoder", "vaisefuder",
        "vaitomarnocu", "tomarnocu"
    );

    /**
     * Expressões compostas (detectadas na frase normalizada com limites de palavra).
     * Inclui ofensas direcionadas e insultos racistas/discriminatórios sem barrar uso técnico legítimo.
     */
    private static final List<Pattern> FRASES_PROIBIDAS = List.of(
        frase("filho da puta"),
        frase("filha da puta"),
        frase("filhos da puta"),
        frase("vai se foder"),
        frase("vai se fuder"),
        frase("va se foder"),
        frase("va se fuder"),
        frase("vai tomar no cu"),
        frase("va tomar no cu"),
        frase("tomar no cu"),
        frase("toma no cu"),
        frase("pau no cu"),
        frase("pau no seu cu"),
        frase("pau no teu cu"),
        frase("vai a merda"),
        frase("vai pra merda"),
        frase("vai pro inferno"),
        frase("vai se lascar"),
        frase("vai dar o cu"),
        frase("chupa meu pau"),
        frase("chupa rola"),
        frase("cala a boca"),
        frase("seu lixo"),
        frase("sua lixo"),
        frase("lixo humano"),
        frase("seu ladrao"),
        frase("sua ladra"),
        frase("voce e ladrao"),
        frase("vc e ladrao"),
        frase("seu bandido"),
        frase("voce e bandido"),
        frase("vc e bandido"),
        frase("seu golpista de merda"),
        frase("seu macaco"),
        frase("sua macaca"),
        frase("macaco imundo"),
        frase("preto imundo"),
        frase("preto fedido"),
        frase("negro imundo"),
        frase("crioulo"),
        frase("foda se")
    );

    /** Abreviações e palavrões curtos que frequentemente tentam burlar separando por espaços/pontos ("f d p", "v.s.f"). */
    private static final Set<String> SIGLAS_ESPACADAS = Set.of(
        "fdp", "vsf", "vtnc", "vtmnc", "tnc", "pqp", "krl", "krlh", "crl", "crlh", "pnc", "bct",
        "puta", "porra", "merda", "bosta", "cuzao", "foda", "caralho", "arrombado", "otario", "babaca", "idiota", "imbecil"
    );

    private static Pattern frase(String literal) {
        return Pattern.compile("(?<![a-z])" + Pattern.quote(literal) + "(?![a-z])");
    }

    /** Verifica se o texto contém palavrão, abreviação ofensiva ou xingamento. */
    public boolean contemOfensa(String texto) {
        if (texto == null || texto.isBlank()) return false;

        // 1) Normalização padrão (sem acentos, minúsculas, mantendo palavras)
        String semAcento = removerAcentos(texto).toLowerCase(Locale.ROOT);
        String comLeet = decodificarLeet(semAcento);

        if (analisarTextoLimpo(semAcento)) return true;
        if (!comLeet.equals(semAcento) && analisarTextoLimpo(comLeet)) return true;

        // 2) Detecta censura com separadores entre letras (ex.: "f.d.p", "f d p", "v-s-f", "p_u_t_a")
        if (detectarLetrasSeparadas(semAcento) || detectarLetrasSeparadas(comLeet)) {
            return true;
        }

        // 3) Detecta censura parcial com asterisco em raízes óbvias (ex.: "f*da", "p*ta", "c*ralho", "m*rda")
        if (detectarCensuraComAsterisco(semAcento)) {
            return true;
        }

        return false;
    }

    /** Valida mensagem de chat e lança {@link ConteudoOfensivoException} se ofensiva. */
    public void validarMensagemChat(String texto) {
        if (contemOfensa(texto)) {
            throw new ConteudoOfensivoException(MSG_CHAT);
        }
    }

    /** Valida texto público (avaliação, pedido, proposta) e bloqueia se ofensivo. */
    public void validarTextoPublico(String texto) {
        if (contemOfensa(texto)) {
            throw new ConteudoOfensivoException(MSG_GENERICA);
        }
    }

    private boolean analisarTextoLimpo(String base) {
        // Substitui qualquer pontuação por espaço para isolar tokens e frases
        String somenteLetras = ESPACO_EXTRA.matcher(base.replaceAll("[^a-z]+", " ")).replaceAll(" ").trim();
        if (somenteLetras.isEmpty()) return false;

        // Checa frases compostas (na versão original e colapsando letras repetidas como "vaaaai tomar no cuuu")
        String fraseColapsada = LETRAS_REPETIDAS.matcher(somenteLetras).replaceAll("$1");
        String fraseSemDuplas = LETRAS_DUPLAS.matcher(somenteLetras).replaceAll("$1");

        for (Pattern p : FRASES_PROIBIDAS) {
            if (p.matcher(somenteLetras).find()
                || p.matcher(fraseColapsada).find()
                || p.matcher(fraseSemDuplas).find()) {
                return true;
            }
        }

        // Checa cada token isoladamente
        for (String tok : somenteLetras.split(" ")) {
            if (tok.isEmpty()) continue;
            if (TOKENS_PROIBIDOS.contains(tok)) return true;

            // Colapsa 3+ letras repetidas ("pooorraaa" -> "porra", "fdpppp" -> "fdp", "cuuuu" -> "cu")
            String colapsado3 = LETRAS_REPETIDAS.matcher(tok).replaceAll("$1");
            if (TOKENS_PROIBIDOS.contains(colapsado3)) return true;

            // Colapsa qualquer letra dupla ("ppoorrraa" -> "pora", "ffddpp" -> "fdp", "vvssff" -> "vsf")
            String semDuplas = LETRAS_DUPLAS.matcher(tok).replaceAll("$1");
            // Evita falso positivo em palavras curtas de 2 letras que só tinham letra dupla legítima (ex.: "cc")
            if (semDuplas.length() >= 3 && TOKENS_PROIBIDOS.contains(semDuplas)) return true;
        }
        return false;
    }

    /**
     * Captura sequências de letras soltas separadas por espaço/ponto/hífen/sublinhado,
     * como "f d p", "v.s.f", "v t n c", "p-u-t-a", "p.q.p".
     */
    private boolean detectarLetrasSeparadas(String base) {
        // 1) Separação por pontuação dentro de um "token" (ex.: f.d.p, v-s-f, p_u_t_a)
        String[] blocos = base.split("\\s+");
        for (String bloco : blocos) {
            String limpo = bloco.replaceAll("[^a-z]", "");
            if (limpo.length() >= 3 && bloco.length() > limpo.length()) {
                // Só trata como burla se o bloco tiver separador entre letras (não pontuação só no fim tipo "ok.")
                String miolo = bloco.replaceAll("^[^a-z]+|[^a-z]+$", "");
                if (miolo.matches(".*[._\\-*/]+.*")) {
                    if (TOKENS_PROIBIDOS.contains(limpo)
                        || TOKENS_PROIBIDOS.contains(LETRAS_DUPLAS.matcher(limpo).replaceAll("$1"))) {
                        return true;
                    }
                }
            }
        }

        // 2) Sequências de letras isoladas separadas por espaço: "f d p", "v t n c", "p u t a"
        String[] palavras = ESPACO_EXTRA.matcher(base.replaceAll("[^a-z]+", " ")).replaceAll(" ").trim().split(" ");
        StringBuilder acumulador = new StringBuilder();
        for (String w : palavras) {
            if (w.length() == 1) {
                acumulador.append(w);
            } else {
                if (acumulador.length() >= 3 && contemSiglaEspacada(acumulador.toString())) return true;
                acumulador.setLength(0);
            }
        }
        return acumulador.length() >= 3 && contemSiglaEspacada(acumulador.toString());
    }

    private boolean contemSiglaEspacada(String seq) {
        if (SIGLAS_ESPACADAS.contains(seq)) return true;
        for (String sigla : SIGLAS_ESPACADAS) {
            if (seq.contains(sigla)) return true;
        }
        return false;
    }

    private boolean detectarCensuraComAsterisco(String base) {
        Matcher m = TOKEN.matcher(base);
        while (m.find()) {
            String t = m.group();
            if (!t.contains("*")) continue;
            if (t.matches("f\\*+d[aeo].*|p\\*+t[ao]s?|p\\*+rr?a|c\\*+r[a@]l?h?o?|m\\*+rd[ao]|b\\*+st[ao]|arromb\\*+d[ao]|cuz\\*+o?")) {
                return true;
            }
        }
        return false;
    }

    private static String removerAcentos(String texto) {
        String nfd = Normalizer.normalize(texto, Normalizer.Form.NFD);
        return ACENTOS.matcher(nfd).replaceAll("");
    }

    private static String decodificarLeet(String s) {
        StringBuilder sb = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '@': case '4': sb.append('a'); break;
                case '3': sb.append('e'); break;
                case '1': case '!': sb.append('i'); break;
                case '0': sb.append('o'); break;
                case '$': case '5': sb.append('s'); break;
                case '7': sb.append('t'); break;
                default: sb.append(c);
            }
        }
        return sb.toString();
    }
}
