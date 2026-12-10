package com.offerdeman;

import com.offerdeman.model.Prestador;
import com.offerdeman.model.Prestador.UnidadePreco;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class PrestadorPrecoTest {

    private Prestador comPreco(String valor, UnidadePreco unidade) {
        return Prestador.builder()
            .precoBase(valor == null ? null : new BigDecimal(valor))
            .unidadePreco(unidade)
            .build();
    }

    @Test
    void valorInteiroNaoMostraCentavos() {
        assertEquals("A partir de R$ 180/diária", comPreco("180.00", UnidadePreco.DIARIA).resumirPreco());
        assertEquals("A partir de R$ 45/hora", comPreco("45", UnidadePreco.HORA).resumirPreco());
    }

    @Test
    void valorComCentavosUsaVirgula() {
        assertEquals("A partir de R$ 180,50/visita", comPreco("180.50", UnidadePreco.VISITA).resumirPreco());
    }

    @Test
    void valorGrandeUsaPontoNoMilhar() {
        assertEquals("A partir de R$ 1.200/serviço", comPreco("1200.00", UnidadePreco.SERVICO).resumirPreco());
        assertEquals("A partir de R$ 1.250,75/serviço", comPreco("1250.75", UnidadePreco.SERVICO).resumirPreco());
    }

    @Test
    void semPrecoOuSemUnidadeNaoMostraNada() {
        assertNull(comPreco(null, null).resumirPreco());
        assertNull(comPreco("100.00", null).resumirPreco());
        assertNull(comPreco(null, UnidadePreco.HORA).resumirPreco());
    }
}
