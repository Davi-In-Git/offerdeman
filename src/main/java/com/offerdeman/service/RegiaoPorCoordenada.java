package com.offerdeman.service;

import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Descobre em que região do DF fica uma coordenada (ex.: "Taguatinga", "Asa Sul"), sem consultar nenhum serviço de
 * fora: os limites ficam em {@code mapa/regioes-df.txt}, tirados do OpenStreetMap.
 */
@Component
public class RegiaoPorCoordenada {

    // Computador ligado por cabo, sem Wi-Fi nem GPS, erra por dezenas de quilômetros: dá para dizer a cidade, não a região
    static final double PRECISAO_PARA_REGIAO_METROS = 3000;
    static final double PRECISAO_PARA_CIDADE_METROS = 50_000;
    private static final String NO_DF = ", Distrito Federal";
    static final String SO_A_CIDADE = "Brasília" + NO_DF + " (aproximado)";

    // As asas não são regiões administrativas, então não têm limite no mapa: vale a quadra mais próxima
    private static final String PLANO_PILOTO = "Plano Piloto";
    private static final double DISTANCIA_MAXIMA_DA_QUADRA = 1000;
    private static final double DIFERENCA_MINIMA_ENTRE_ASAS = 200;

    private static final double METROS_POR_GRAU_LATITUDE = 110_650;
    private static final double METROS_POR_GRAU_LONGITUDE = 107_100; // na latitude do DF

    private record Regiao(String nome, List<double[]> limites) {}
    private record Quadra(String asa, double latitude, double longitude) {}

    private final List<Regiao> regioes = new ArrayList<>();
    private final List<Quadra> quadras = new ArrayList<>();

    public RegiaoPorCoordenada() throws IOException {
        for (String linha : new ClassPathResource("mapa/regioes-df.txt").getContentAsString(StandardCharsets.UTF_8).split("\\R")) {
            if (linha.startsWith("R ")) {
                regioes.add(new Regiao(linha.substring(2), new ArrayList<>()));
            } else if (linha.startsWith("L ")) {
                regioes.get(regioes.size() - 1).limites().add(numeros(linha.substring(2)));
            } else if (linha.startsWith("Q ")) {
                int espaco = linha.lastIndexOf(' ');
                double[] ponto = numeros(linha.substring(espaco + 1));
                quadras.add(new Quadra(linha.substring(2, espaco), ponto[0], ponto[1]));
            }
        }
    }

    /** Ex.: "Taguatinga, Distrito Federal"; só a cidade se a posição for imprecisa; null se fica fora do DF ou não dá para saber. */
    public String encontrar(double latitude, double longitude, double precisaoMetros) {
        if (!(precisaoMetros >= 0 && precisaoMetros <= PRECISAO_PARA_CIDADE_METROS)) return null;
        return regioes.stream().filter(r -> contem(r, latitude, longitude)).findFirst()
            .map(r -> precisaoMetros > PRECISAO_PARA_REGIAO_METROS ? SO_A_CIDADE
                : (r.nome().equals(PLANO_PILOTO) ? asa(latitude, longitude) : r.nome()) + NO_DF)
            .orElse(null);
    }

    // Conta quantas vezes uma linha reta a partir do ponto cruza o limite: ímpar = está dentro
    private static boolean contem(Regiao regiao, double latitude, double longitude) {
        boolean dentro = false;
        for (double[] p : regiao.limites()) {
            for (int i = 2; i < p.length; i += 2) {
                double lat1 = p[i - 2], lon1 = p[i - 1], lat2 = p[i], lon2 = p[i + 1];
                if ((lat1 > latitude) != (lat2 > latitude)
                    && longitude < (lon2 - lon1) * (latitude - lat1) / (lat2 - lat1) + lon1) dentro = !dentro;
            }
        }
        return dentro;
    }

    private String asa(double latitude, double longitude) {
        String asa = PLANO_PILOTO;
        double menor = DISTANCIA_MAXIMA_DA_QUADRA;
        for (Quadra q : quadras) {
            double d = distancia(q, latitude, longitude);
            if (d < menor) { menor = d; asa = q.asa(); }
        }
        // Em cima da divisa (ex.: Eixo Monumental) as duas asas ficam à mesma distância: não escolhe nenhuma
        for (Quadra q : quadras) {
            if (!q.asa().equals(asa) && distancia(q, latitude, longitude) - menor < DIFERENCA_MINIMA_ENTRE_ASAS) return PLANO_PILOTO;
        }
        return asa;
    }

    private static double distancia(Quadra q, double latitude, double longitude) {
        return Math.hypot((q.latitude() - latitude) * METROS_POR_GRAU_LATITUDE,
            (q.longitude() - longitude) * METROS_POR_GRAU_LONGITUDE);
    }

    private static double[] numeros(String pares) {
        return Arrays.stream(pares.split("[ ,]")).mapToDouble(n -> Integer.parseInt(n) / 100_000.0).toArray();
    }
}
