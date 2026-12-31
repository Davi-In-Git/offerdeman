package com.offerdeman.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.io.IOException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class RegiaoPorCoordenadaTest {

    private final RegiaoPorCoordenada regioes = new RegiaoPorCoordenada();

    RegiaoPorCoordenadaTest() throws IOException {}

    @ParameterizedTest
    @CsvSource({
        "-15.8336, -48.0568, Taguatinga",
        "-15.8197, -48.1077, Ceilândia",
        "-15.8145, -47.9050, Asa Sul",
        "-15.7640, -47.8850, Asa Norte",
        "-15.7631, -47.8706, Asa Norte",
        "-15.7430, -47.9130, Noroeste",
        "-15.7927, -47.8503, Vila Planalto",
        "-15.8390, -48.0260, Águas Claras",
        "-16.0150, -48.0650, Gama",
        "-15.6190, -47.6530, Planaltina",
        "-15.8760, -48.0870, Samambaia",
        "-15.8260, -47.9800, Guará"
    })
    void achaARegiao(double latitude, double longitude, String regiao) {
        assertEquals(regiao + ", Distrito Federal", regioes.encontrar(latitude, longitude, 20));
    }

    @Test
    void naoChuta() {
        assertEquals("Plano Piloto, Distrito Federal", regioes.encontrar(-15.7936, -47.8828, 20), "Rodoviária, entre as duas asas");
        assertNull(regioes.encontrar(-15.7617, -48.2817, 20), "Águas Lindas de Goiás");
        assertNull(regioes.encontrar(-16.0650, -47.9770, 20), "Valparaíso de Goiás");
        assertNull(regioes.encontrar(-23.5505, -46.6333, 20), "São Paulo");
        assertEquals("Brasília, Distrito Federal (aproximado)", regioes.encontrar(-15.8336, -48.0568, 26_000), "computador ligado por cabo");
        assertNull(regioes.encontrar(-23.5505, -46.6333, 26_000), "São Paulo, impreciso");
        assertNull(regioes.encontrar(-15.8336, -48.0568, 200_000), "nem a cidade dá para saber");
        assertNull(regioes.encontrar(-15.8336, -48.0568, Double.NaN));
        assertNull(regioes.encontrar(-15.8336, -48.0568, -1));
        assertNull(regioes.encontrar(Double.NaN, Double.NaN, 20));
    }
}
