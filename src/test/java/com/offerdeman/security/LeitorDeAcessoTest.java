package com.offerdeman.security;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class LeitorDeAcessoTest {

    private static MockHttpServletRequest de(String ip, String pais) {
        MockHttpServletRequest r = new MockHttpServletRequest();
        r.setRemoteAddr(ip);
        if (pais != null) r.addHeader("CF-IPCountry", pais);
        r.addHeader("CF-IPCity", "Cidade Forjada");
        return r;
    }

    @Test
    void emProducaoMostraSoOPaisInformadoPeloProxy() {
        LeitorDeAcesso leitor = new LeitorDeAcesso("CF-IPCountry");
        assertEquals("Brasil", leitor.localizacao(de("203.0.113.9", "BR")));
        assertEquals("Portugal", leitor.localizacao(de("203.0.113.9", "PT")));
        assertNull(leitor.localizacao(de("203.0.113.9", "XX")), "desconhecido");
        assertNull(leitor.localizacao(de("203.0.113.9", "T1")), "rede Tor");
        assertNull(leitor.localizacao(de("203.0.113.9", "<b>")));
        assertNull(leitor.localizacao(de("10.0.0.1", null)), "sem o cabeçalho não chuta");
    }

    @Test
    void semProxyIgnoraCabecalhosDoVisitante() {
        LeitorDeAcesso leitor = new LeitorDeAcesso("");
        assertEquals("Rede local", leitor.localizacao(de("127.0.0.1", "PT")));
        assertEquals("Rede local", leitor.localizacao(de("0:0:0:0:0:0:0:1", null)));
        assertEquals("Rede local", leitor.localizacao(de("192.168.0.15", null)));
        assertNull(leitor.localizacao(de("203.0.113.9", "PT")));
    }
}
