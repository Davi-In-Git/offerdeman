package com.offerdeman.service;

import com.offerdeman.model.Message;
import org.springframework.stereotype.Service;

import java.text.Normalizer;
import java.util.regex.Pattern;

/**
 * Primeira camada contra golpes no chat: procura combinações de palavras típicas e devolve o tipo de alerta.
 * Nada é bloqueado; quem recebe a mensagem vê uma faixa de aviso. Palavras soltas ("código", "sinal", "pix")
 * não disparam nada, porque são comuns ("o código do portão é 1234", "sem sinal de wifi").
 */
@Service
public class ChatSafetyService {

    // código de verificação (clonagem de WhatsApp): "código" + SMS/WhatsApp/verificação/celular, ou "6 dígitos"
    private static final Pattern PEDE_CODIGO = Pattern.compile("\\b(codigo|token)\\b");
    private static final Pattern CONTEXTO_CODIGO = Pattern.compile(
        "\\b(sms|verificacao|whats\\w*|zap\\w*|wpp|(no|pro|para o) (seu )?celular|(6|seis) digitos)\\b");

    // dados de pagamento ou de segurança
    private static final Pattern DADOS_SENSIVEIS = Pattern.compile(
        "\\bsenha (do|da|de) (seu |sua )?(banco|cartao|conta|app|aplicativo)\\b"
        + "|\\bcv[vc]\\b"
        + "|\\b(numero|dados|foto) (do|de) (seu )?cartao\\b"
        + "|\\bcodigo de seguranca\\b");

    // pagamento antecipado por Pix/transferência
    private static final Pattern ANTECIPADO = Pattern.compile(
        "\\b(sinal|adiantad[oa]|adiantamento|antecipad[oa]|metade (antes|agora)|antes do servico|antes de ir)\\b");
    private static final Pattern FORMA_PAGAMENTO = Pattern.compile("\\b(pix|transferencia|deposito)\\b");

    // links encurtados escondem o endereço real
    private static final Pattern LINK_ENCURTADO = Pattern.compile(
        "\\b(bit\\.ly|tinyurl\\.com|cutt\\.ly|rb\\.gy|is\\.gd|t\\.ly|goo\\.gl|shorturl\\.at|ow\\.ly|tiny\\.cc)/");

    // conversa indo para fora do app: WhatsApp/Telegram ou um celular (com ou sem DDD)
    private static final Pattern FORA_DO_APP = Pattern.compile(
        "\\b(whats\\w*|zap\\w*|wpp|wzap|telegram)\\b|\\bwa\\.me/"
        + "|(?<!\\d)(\\(?\\d{2}\\)?[\\s.-]?)?9[\\s.-]?\\d{4}[\\s.-]?\\d{4}(?!\\d)");

    /** Tipo de alerta da mensagem, na ordem de gravidade, ou null se nada chamou atenção. */
    public Message.Alerta analisar(String conteudo) {
        if (conteudo == null || conteudo.isBlank()) return null;
        String texto = normalizar(conteudo);

        if (PEDE_CODIGO.matcher(texto).find() && CONTEXTO_CODIGO.matcher(texto).find()) return Message.Alerta.CODIGO;
        if (DADOS_SENSIVEIS.matcher(texto).find()) return Message.Alerta.DADOS;
        if (ANTECIPADO.matcher(texto).find() && FORMA_PAGAMENTO.matcher(texto).find()) return Message.Alerta.PAGAMENTO;
        if (LINK_ENCURTADO.matcher(texto).find()) return Message.Alerta.LINK;
        if (FORA_DO_APP.matcher(texto).find()) return Message.Alerta.WHATSAPP;
        return null;
    }

    // minúsculas e sem acento: "CÓDIGO", "Código" e "codigo" valem igual
    private String normalizar(String s) {
        return Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase();
    }
}
