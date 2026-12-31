package com.offerdeman;

import com.offerdeman.exception.ConteudoOfensivoException;
import com.offerdeman.service.FiltroOfensasService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.*;

class FiltroOfensasServiceTest {

    private final FiltroOfensasService filtro = new FiltroOfensasService();

    @ParameterizedTest
    @ValueSource(strings = {
        "vai se foder",
        "seu fdp",
        "FDP demais",
        "f d p",
        "f.d.p",
        "v.s.f",
        "vsf cara",
        "vtnc",
        "v t n c",
        "vtmnc",
        "tnc",
        "pqp que demora",
        "krl",
        "krlh mano",
        "crlh",
        "pnc",
        "bct",
        "pooorraaa",
        "p0rr@",
        "c@r@lho",
        "m3rd@",
        "f0d@-se",
        "p-u-t-a",
        "p u t a",
        "f*da-se",
        "p*ta que pariu",
        "seu arrombado",
        "filho da puta",
        "vai tomar no cu",
        "cuzao",
        "cuzão",
        "seu otário",
        "imbecil",
        "idiota",
        "babaca",
        "escroto",
        "seu lixo",
        "seu ladrão",
        "seu macaco"
    })
    void bloqueiaPalavroesAbreviacoesEBurlas(String textoOfensivo) {
        assertTrue(filtro.contemOfensa(textoOfensivo), "Deveria bloquear: " + textoOfensivo);
        assertThrows(ConteudoOfensivoException.class, () -> filtro.validarMensagemChat(textoOfensivo));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "Bom dia! Você atende no fds?",
        "Rola fazer o serviço amanhã às 14h?",
        "Qual o custo para formatar o computador?",
        "Preciso de um eletricista em Taguatinga Norte, curto atendimento rápido.",
        "Pode me enviar o documento ou recibo pelo chat?",
        "Escuta, vamos discutir o orçamento amanhã pela manhã.",
        "Quero instalar câmera de segurança contra ladrão no portão.",
        "Meu carro furou o pneu, você traz macaco hidráulico?",
        "Preciso desentupir a caixa de gordura da cozinha.",
        "O pedreiro vai precisar de picareta e saco de cimento.",
        "O furo na parede do banheiro está vazando água.",
        "A almofada do sofá precisa de higienização.",
        "Tudo certo, combinado R$ 180 para sexta-feira às 9h."
    })
    void naoGeraFalsoPositivoEmConversasDeServico(String textoNormal) {
        assertFalse(filtro.contemOfensa(textoNormal), "Não deveria bloquear texto normal: " + textoNormal);
        assertDoesNotThrow(() -> filtro.validarMensagemChat(textoNormal));
    }

    @Test
    void textoNuloOuVazioPassaSemErro() {
        assertFalse(filtro.contemOfensa(null));
        assertFalse(filtro.contemOfensa("   "));
    }
}
