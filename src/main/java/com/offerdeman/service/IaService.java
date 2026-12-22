package com.offerdeman.service;

import com.offerdeman.dto.IaRequestDTO;
import com.offerdeman.dto.IaResponseDTO;
import com.offerdeman.model.Prestador;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
@Slf4j
public class IaService {

    private static final String ANTHROPIC_URL = "https://api.anthropic.com/v1/messages";
    private static final String ANTHROPIC_VERSION = "2023-06-01";
    private static final String MODEL = "claude-3-5-haiku-latest";

    private final RestTemplate restTemplate = criarRestTemplate();

    @Value("${app.anthropic.api-key:}")
    private String apiKey;

    public IaResponseDTO descricaoPrestador(IaRequestDTO dto) {
        String categoria = nomeDaCategoria(dto.getCategoria());
        String regiao = formatarNome(dto.getRegiao());
        String prompt = "Escreva uma descrição profissional curta (3 a 4 frases, máximo 350 caracteres) para um "
            + "prestador de serviços no Distrito Federal que trabalha como " + categoria
            + (regiao != null && !regiao.isBlank() ? " e atende na região de " + regiao : "")
            + ". " + (dto.getObservacao() != null && !dto.getObservacao().isBlank()
                ? "Destaque o seguinte: " + dto.getObservacao().trim() : "")
            + " Escreva em português, sem emojis e sem quebras de linha. Responda apenas com a descrição.";

        String texto = chamarAnthropic(prompt);
        if (texto == null) {
            texto = fallbackPrestador(categoria, regiao, dto.getObservacao());
        }
        return new IaResponseDTO(texto);
    }

    public IaResponseDTO descricaoPedido(IaRequestDTO dto) {
        String categoria = nomeDaCategoria(dto.getCategoria());
        String regiao = formatarNome(dto.getRegiao());
        String prompt = "Escreva uma descrição curta e objetiva (2 a 3 frases, máximo 250 caracteres) de um pedido "
            + "de serviço de " + categoria + " na região de " + regiao + "."
            + (dto.getObservacao() != null && !dto.getObservacao().isBlank()
                ? " Detalhes do serviço: " + dto.getObservacao().trim() + "." : "")
            + " Escreva em português, sem emojis e sem quebras de linha. Responda apenas com a descrição.";

        String texto = chamarAnthropic(prompt);
        if (texto == null) {
            texto = fallbackPedido(categoria, regiao, dto.getObservacao());
        }
        return new IaResponseDTO(texto);
    }

    private String chamarAnthropic(String prompt) {
        if (apiKey == null || apiKey.isBlank()) {
            return null;
        }

        try {
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            headers.set("x-api-key", apiKey);
            headers.set("anthropic-version", ANTHROPIC_VERSION);

            Map<String, Object> mensagem = new HashMap<>();
            mensagem.put("role", "user");
            mensagem.put("content", prompt);

            Map<String, Object> body = new HashMap<>();
            body.put("model", MODEL);
            body.put("max_tokens", 300);
            body.put("messages", List.of(mensagem));

            Map<?, ?> resposta = restTemplate.postForObject(
                ANTHROPIC_URL, new HttpEntity<>(body, headers), Map.class);

            if (resposta == null || !(resposta.get("content") instanceof List)) return null;

            List<?> conteudo = (List<?>) resposta.get("content");
            for (Object item : conteudo) {
                if (item instanceof Map) {
                    Object tipo = ((Map<?, ?>) item).get("type");
                    if ("text".equals(String.valueOf(tipo))) {
                        Object texto = ((Map<?, ?>) item).get("text");
                        if (texto != null && !texto.toString().isBlank()) {
                            return texto.toString().trim();
                        }
                    }
                }
            }
        } catch (Exception e) {
            log.warn("Falha ao chamar a API da Anthropic, usando descrição local. {}", e.getMessage());
        }
        return null;
    }

    private RestTemplate criarRestTemplate() {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(10000);
        factory.setReadTimeout(20000);
        return new RestTemplate(factory);
    }

    private String fallbackPrestador(String categoria, String regiao, String observacao) {
        List<String> base = new ArrayList<>();
        base.add("Profissional de " + categoria + " com atendimento em " + regiao + " e região.");
        base.add(descricaoEspecifica(categoria));
        if (observacao != null && !observacao.isBlank()) {
            base.add(observacao.trim().replaceAll("\\s+", " "));
        }
        base.add("Solicite um orçamento sem compromisso e garanta um serviço bem executado no prazo combinado.");
        return String.join(" ", base);
    }

    private String fallbackPedido(String categoria, String regiao, String observacao) {
        String detalhe = (observacao != null && !observacao.isBlank())
            ? observacao.trim().replaceAll("\\s+", " ")
            : "Serviço de " + categoria + " em domicílio, com material e mão de obra a combinar.";
        return "Preciso de um profissional de " + categoria + " na região de " + regiao
            + ". " + detalhe
            + " Aguardo orçamentos com valor e prazo estimado.";
    }

    private String descricaoEspecifica(String categoria) {
        switch (categoria == null ? "" : categoria.toLowerCase()) {
            case "eletricista":
                return "Experiência em instalações, reparos e manutenção de sistemas elétricos residenciais e comerciais, "
                    + "com trabalho dentro das normas de segurança.";
            case "encanador":
                return "Atuação em desentupimentos, consertos de vazamentos, troca de torneiras e instalações hidráulicas "
                    + "com acabamento caprichado e garantia de serviço.";
            case "pintor":
                return "Pintura interna e externa, textura e acabamentos com preparação cuidadosa das superfícies "
                    + "e uso de tintas de qualidade.";
            case "diarista":
                return "Serviços de limpeza e organização com flexibilidade de horários, atenção aos detalhes "
                    + "e atendimento personalizado para cada cliente.";
            case "pedreiro":
                return "Pequenas obras e reformas: alvenaria, reboco, contrapiso, assentamento de piso e azulejo, "
                    + "com acabamento caprichado e obra limpa.";
            case "marido de aluguel":
                return "Pequenos consertos e instalações do dia a dia: prateleiras, cortinas, chuveiros, suportes de TV "
                    + "e ajustes gerais na casa, com agilidade e cuidado.";
            case "dedetizador":
                return "Controle de baratas, formigas, cupins, ratos e outras pragas, com produtos adequados "
                    + "e orientação de segurança para família e animais.";
            case "piscineiro":
                return "Limpeza, aspiração e tratamento da água da piscina, com controle de cloro e pH "
                    + "e manutenção periódica.";
            case "técnico de eletrodomésticos":
                return "Conserto e manutenção de geladeiras, máquinas de lavar, micro-ondas e outros eletrodomésticos, "
                    + "com diagnóstico claro antes do serviço.";
            default:
                return "Serviço realizado com qualidade, pontualidade e preço justo, sempre priorizando a satisfação do cliente.";
        }
    }

    // O front manda o nome técnico do serviço (ex.: MONTADOR_MOVEIS); no texto vai o nome de verdade ("Montador de móveis").
    private String nomeDaCategoria(String valor) {
        if (valor == null || valor.isBlank()) return "";
        try {
            return Prestador.Categoria.valueOf(valor.trim().toUpperCase()).getLabel();
        } catch (IllegalArgumentException e) {
            return formatarNome(valor);
        }
    }

    private String formatarNome(String valor) {
        if (valor == null || valor.isBlank()) return "";
        String[] partes = valor.replace('_', ' ').trim().toLowerCase().split("\\s+");
        StringBuilder sb = new StringBuilder();
        for (String p : partes) {
            if (!p.isEmpty()) {
                sb.append(Character.toUpperCase(p.charAt(0))).append(p.substring(1)).append(' ');
            }
        }
        return sb.toString().trim();
    }
}
