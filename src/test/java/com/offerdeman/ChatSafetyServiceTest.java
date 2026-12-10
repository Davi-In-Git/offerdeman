package com.offerdeman;

import com.offerdeman.model.Message.Alerta;
import com.offerdeman.service.ChatSafetyService;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class ChatSafetyServiceTest {

    private final ChatSafetyService service = new ChatSafetyService();

    @Test
    void avisaPedidoDeCodigoDeVerificacao() {
        assertEquals(Alerta.CODIGO, service.analisar("Me passa o código que chegou por SMS"));
        assertEquals(Alerta.CODIGO, service.analisar("CÓDIGO DE VERIFICAÇÃO do whatsapp, por favor"));
        assertEquals(Alerta.CODIGO, service.analisar("manda o codigo de 6 dígitos que chegou no seu celular"));
    }

    @Test
    void avisaPagamentoAntecipado() {
        assertEquals(Alerta.PAGAMENTO, service.analisar("Manda o sinal no Pix pra eu comprar o material"));
        assertEquals(Alerta.PAGAMENTO, service.analisar("preciso de um adiantamento por transferência antes de ir"));
    }

    @Test
    void avisaDadosDePagamentoOuSeguranca() {
        assertEquals(Alerta.DADOS, service.analisar("me passa a senha do banco pra eu conferir"));
        assertEquals(Alerta.DADOS, service.analisar("qual o CVV do cartão?"));
        assertEquals(Alerta.DADOS, service.analisar("manda uma foto do cartão"));
    }

    @Test
    void avisaLinkEncurtado() {
        assertEquals(Alerta.LINK, service.analisar("olha o orçamento aqui bit.ly/3xYz9"));
        assertEquals(Alerta.LINK, service.analisar("https://tinyurl.com/abc123"));
    }

    @Test
    void avisaQuandoAConversaVaiParaForaDoApp() {
        assertEquals(Alerta.WHATSAPP, service.analisar("me chama no zap"));
        assertEquals(Alerta.WHATSAPP, service.analisar("Meu WhatsApp é esse mesmo"));
        assertEquals(Alerta.WHATSAPP, service.analisar("fala comigo no Telegram"));
        assertEquals(Alerta.WHATSAPP, service.analisar("meu número: (61) 99876-5432"));
        assertEquals(Alerta.WHATSAPP, service.analisar("61998765432"));
        assertEquals(Alerta.WHATSAPP, service.analisar("https://wa.me/5561998765432"));
    }

    @Test
    void codigoVenceWhatsappQuandoOsDoisAparecem() {
        assertEquals(Alerta.CODIGO, service.analisar("me manda o código que chegou no WhatsApp"));
    }

    @Test
    void naoAvisaConversaNormal() {
        assertNull(service.analisar("O código do portão é 1234"));
        assertNull(service.analisar("o código do condomínio mudou, é 5588"));
        assertNull(service.analisar("Aqui está sem sinal de wifi"));
        assertNull(service.analisar("Pago no Pix depois que terminar o serviço"));
        assertNull(service.analisar("Preciso do seu CPF para emitir a nota"));
        assertNull(service.analisar("A senha do wifi é casa123"));
        assertNull(service.analisar("Posso passar amanhã às 14h, fica R$ 160,00"));
        assertNull(service.analisar("Meu CEP é 71936-250"));
        assertNull(service.analisar("   "));
        assertNull(service.analisar(null));
    }
}
