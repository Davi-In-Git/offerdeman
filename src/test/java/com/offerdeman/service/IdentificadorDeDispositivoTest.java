package com.offerdeman.service;

import com.offerdeman.model.SessaoDispositivo.Tipo;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.assertEquals;

class IdentificadorDeDispositivoTest {

    @ParameterizedTest
    @CsvSource(delimiter = '|', nullValues = "NULO", value = {
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/143.0.0.0 Safari/537.36|COMPUTADOR|Windows|Chrome",
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/143.0.0.0 Safari/537.36 Edg/143.0.0.0|COMPUTADOR|Windows|Edge",
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/142.0.0.0 Safari/537.36 OPR/126.0.0.0|COMPUTADOR|Windows|Opera",
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:146.0) Gecko/20100101 Firefox/146.0|COMPUTADOR|Windows|Firefox",
        "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.1 Safari/605.1.15|COMPUTADOR|Mac|Safari",
        "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/143.0.0.0 Safari/537.36|COMPUTADOR|Linux|Chrome",
        "Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/143.0.0.0 Mobile Safari/537.36|CELULAR|Android|Chrome",
        "Mozilla/5.0 (Linux; Android 14; SM-X210) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/143.0.0.0 Safari/537.36|TABLET|Android|Chrome",
        "Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) SamsungBrowser/28.0 Chrome/130.0.0.0 Mobile Safari/537.36|CELULAR|Android|Samsung Internet",
        "Mozilla/5.0 (iPhone; CPU iPhone OS 18_1 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.1 Mobile/15E148 Safari/604.1|CELULAR|iPhone|Safari",
        "Mozilla/5.0 (iPhone; CPU iPhone OS 18_1 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) CriOS/143.0.0.0 Mobile/15E148 Safari/604.1|CELULAR|iPhone|Chrome",
        "curl/8.10.1|DESCONHECIDO|Dispositivo desconhecido|Navegador desconhecido",
        "NULO|DESCONHECIDO|Dispositivo desconhecido|Navegador desconhecido"
    })
    void identifica(String userAgent, Tipo tipo, String sistema, String navegador) {
        assertEquals(new IdentificadorDeDispositivo.Dispositivo(tipo, sistema, navegador),
            IdentificadorDeDispositivo.identificar(userAgent));
    }
}
