package com.offerdeman.service;

import com.offerdeman.dto.IaRequestDTO;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * "Gerar descrição com IA" sem chave da Anthropic (texto montado no próprio servidor).
 * A página manda o que está na caixa de descrição como observação, então clicar de novo
 * reenviava o texto gerado antes: ele não pode ser repetido dentro do novo.
 */
class IaServiceTest {

    private final IaService ia = new IaService(); // sem ANTHROPIC_API_KEY: usa o texto local

    private String gerarPrestador(String categoria, String regiao, String caixa) {
        return ia.descricaoPrestador(new IaRequestDTO(categoria, regiao, caixa)).getDescricao();
    }

    private String gerarPedido(String categoria, String regiao, String caixa) {
        return ia.descricaoPedido(new IaRequestDTO(categoria, regiao, caixa)).getDescricao();
    }

    @Test
    void clicarVariasVezesNaoRepeteODescricaoDoPrestador() {
        String primeira = gerarPrestador("ELETRICISTA", "Todo o Distrito Federal", "");
        String segunda = gerarPrestador("ELETRICISTA", "Todo o Distrito Federal", primeira);
        String terceira = gerarPrestador("ELETRICISTA", "Todo o Distrito Federal", segunda);

        assertThat(segunda).isEqualTo(primeira);
        assertThat(terceira).isEqualTo(primeira);
        assertThat(primeira.split("Solicite um orçamento", -1)).hasSize(2); // aparece uma vez só
    }

    @Test
    void oQueAPessoaEscreveuFicaUmaVezSo() {
        String nota = "Tenho 15 anos de experiência e atendo aos sábados.";
        String primeira = gerarPrestador("ELETRICISTA", "Todo o Distrito Federal", nota);
        String segunda = gerarPrestador("ELETRICISTA", "Todo o Distrito Federal", primeira);

        assertThat(primeira).contains(nota);
        assertThat(segunda).isEqualTo(primeira);
        assertThat(segunda.split("15 anos", -1)).hasSize(2);
    }

    @Test
    void textoJaRepetidoPorCliquesAntigosVoltaAoNormal() {
        String limpa = gerarPrestador("ELETRICISTA", "Todo o Distrito Federal", "");
        String baguncada = limpa + " " + limpa + " " + limpa; // como ficou antes da correção
        assertThat(gerarPrestador("ELETRICISTA", "Todo o Distrito Federal", baguncada)).isEqualTo(limpa);
    }

    @Test
    void trocarOServicoNaoArrastaOTextoDoServicoAnterior() {
        String eletricista = gerarPrestador("ELETRICISTA", "Todo o Distrito Federal", "");
        String pintor = gerarPrestador("PINTOR", "Todo o Distrito Federal", eletricista);

        assertThat(pintor).isEqualTo(gerarPrestador("PINTOR", "Todo o Distrito Federal", ""));
        assertThat(pintor).doesNotContain("sistemas elétricos");
    }

    @Test
    void clicarVariasVezesNaoRepeteOPedido() {
        String primeira = gerarPedido("ENCANADOR", "Taguatinga Norte", "Vazamento embaixo da pia.");
        String segunda = gerarPedido("ENCANADOR", "Taguatinga Norte", primeira);

        assertThat(segunda).isEqualTo(primeira);
        assertThat(segunda.split("Vazamento", -1)).hasSize(2);

        String semDetalhe = gerarPedido("ENCANADOR", "Taguatinga Norte", "");
        assertThat(gerarPedido("ENCANADOR", "Taguatinga Norte", semDetalhe)).isEqualTo(semDetalhe);
    }

    @Test
    void nomeDoLocalFicaComoAPaginaMandou() {
        assertThat(gerarPrestador("ELETRICISTA", "Todo o Distrito Federal", ""))
            .startsWith("Profissional de Eletricista com atendimento em Todo o Distrito Federal e região.");
        assertThat(gerarPrestador("DIARISTA", "Taguatinga (toda a região), Águas Claras", ""))
            .contains("Taguatinga (toda a região), Águas Claras");
    }

    @Test
    void todosOsServicosTemTextoEspecificoENaoRepetem() {
        for (com.offerdeman.model.Prestador.Categoria cat : com.offerdeman.model.Prestador.Categoria.values()) {
            String primeira = gerarPrestador(cat.name(), "Todo o Distrito Federal", "");
            String segunda = gerarPrestador(cat.name(), "Todo o Distrito Federal", primeira);
            assertThat(primeira)
                .as("Serviço %s deve ter texto específico (não genérico)", cat.name())
                .doesNotContain("sempre priorizando a satisfação do cliente");
            assertThat(segunda)
                .as("Serviço %s não deve duplicar texto ao gerar novamente", cat.name())
                .isEqualTo(primeira);
        }
    }
}
