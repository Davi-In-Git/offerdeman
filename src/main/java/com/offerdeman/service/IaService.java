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
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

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

    // Frases fixas que o próprio gerador escreve. A página manda o que está na caixa de descrição como
    // "observação"; se a pessoa clicar de novo, essa caixa já tem um texto gerado. Sem tirar essas frases,
    // cada clique embrulhava o texto anterior e a descrição crescia repetida.
    private static final String FECHO_PRESTADOR =
        "Solicite um orçamento sem compromisso e garanta um serviço bem executado no prazo combinado.";
    private static final String FECHO_PEDIDO = "Aguardo orçamentos com valor e prazo estimado.";

    public IaResponseDTO descricaoPrestador(IaRequestDTO dto) {
        String categoria = nomeDaCategoria(dto.getCategoria());
        String regiao = nomeDaRegiao(dto.getRegiao());
        String observacao = somenteOQueAPessoaEscreveu(dto.getObservacao());
        String prompt = "Escreva uma descrição profissional curta (3 a 4 frases, máximo 350 caracteres) para um "
            + "prestador de serviços no Distrito Federal que trabalha como " + categoria
            + (!regiao.isBlank() ? " e atende na região de " + regiao : "")
            + ". " + (!observacao.isBlank() ? "Destaque o seguinte: " + observacao : "")
            + " Escreva em português, sem emojis e sem quebras de linha. Responda apenas com a descrição.";

        String texto = chamarAnthropic(prompt);
        if (texto == null) {
            texto = fallbackPrestador(categoria, regiao, observacao);
        }
        return new IaResponseDTO(texto);
    }

    public IaResponseDTO descricaoPedido(IaRequestDTO dto) {
        String categoria = nomeDaCategoria(dto.getCategoria());
        String regiao = nomeDaRegiao(dto.getRegiao());
        String observacao = somenteOQueAPessoaEscreveu(dto.getObservacao());
        String prompt = "Escreva uma descrição curta e objetiva (2 a 3 frases, máximo 250 caracteres) de um pedido "
            + "de serviço de " + categoria + " na região de " + regiao + "."
            + (!observacao.isBlank() ? " Detalhes do serviço: " + observacao : "")
            + " Escreva em português, sem emojis e sem quebras de linha. Responda apenas com a descrição.";

        String texto = chamarAnthropic(prompt);
        if (texto == null) {
            texto = fallbackPedido(categoria, regiao, observacao);
        }
        return new IaResponseDTO(texto);
    }

    /**
     * Tira da observação as frases que o gerador escreve sozinho (abertura, texto do serviço, fechamento)
     * e as frases repetidas, deixando só o que a pessoa escreveu. Assim gerar de novo dá o mesmo texto,
     * em vez de repetir o anterior dentro do novo.
     */
    static String somenteOQueAPessoaEscreveu(String observacao) {
        if (observacao == null || observacao.isBlank()) return "";
        Set<String> frasesDoGerador = new HashSet<>();
        frasesDoGerador.add(normalizar(FECHO_PRESTADOR));
        frasesDoGerador.add(normalizar(FECHO_PEDIDO));
        frasesDoGerador.add(normalizar(descricaoEspecifica("")));
        for (Prestador.Categoria c : Prestador.Categoria.values()) {
            frasesDoGerador.add(normalizar(descricaoEspecifica(c.getLabel())));
        }

        Set<String> vistas = new HashSet<>();
        List<String> sobram = new ArrayList<>();
        for (String frase : observacao.trim().replaceAll("\\s+", " ").split("(?<=[.!?])\\s+")) {
            String chave = normalizar(frase);
            if (chave.isEmpty() || frasesDoGerador.contains(chave)) continue;
            if (chave.startsWith("profissional de ") && chave.contains(" com atendimento em ")) continue;
            if (chave.startsWith("preciso de um profissional de ")) continue;
            if (chave.startsWith("serviço de ") && chave.endsWith("com material e mão de obra a combinar.")) continue;
            if (!vistas.add(chave)) continue; // frase repetida
            sobram.add(frase.trim());
        }
        return String.join(" ", sobram);
    }

    private static String normalizar(String frase) {
        return frase == null ? "" : frase.trim().replaceAll("\\s+", " ").toLowerCase();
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

    // "observacao" já chega limpa por somenteOQueAPessoaEscreveu
    private String fallbackPrestador(String categoria, String regiao, String observacao) {
        List<String> base = new ArrayList<>();
        base.add("Profissional de " + categoria + " com atendimento em " + regiao + " e região.");
        base.add(descricaoEspecifica(categoria));
        if (!observacao.isBlank()) {
            base.add(observacao);
        }
        base.add(FECHO_PRESTADOR);
        return String.join(" ", base);
    }

    private String fallbackPedido(String categoria, String regiao, String observacao) {
        String detalhe = !observacao.isBlank()
            ? observacao
            : "Serviço de " + categoria + " em domicílio, com material e mão de obra a combinar.";
        return "Preciso de um profissional de " + categoria + " na região de " + regiao
            + ". " + detalhe + " " + FECHO_PEDIDO;
    }

    private static String descricaoEspecifica(String categoria) {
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
            case "chaveiro":
                return "Abertura de portas e veículos, troca e instalação de fechaduras comuns e digitais e cópias de chaves, "
                    + "com atendimento ágil e seguro.";
            case "desentupidor":
                return "Desentupimento de pias, ralos, vasos sanitários, caixas de gordura e tubulações de esgoto "
                    + "sem quebra-quebra desnecessário.";
            case "técnico de ar-condicionado":
                return "Instalação, limpeza completa, recarga de gás e manutenção de aparelhos split e janela, "
                    + "preservando a garantia e a eficiência do equipamento.";
            case "telhadista e calheiro":
                return "Reparo de goteiras, troca de telhas quebradas, instalação e limpeza de calhas e rufos "
                    + "para proteger o imóvel contra chuvas.";
            case "impermeabilizador":
                return "Tratamento de infiltrações, umidade e vazamentos em lajes, telhados, banheiros e paredes "
                    + "com produtos de alta durabilidade.";
            case "técnico de portão e interfone":
                return "Instalação e conserto de motores de portão eletrônico, controles, travas elétricas e interfones "
                    + "residenciais e de condomínios.";
            case "técnico de câmeras e alarmes":
                return "Instalação e manutenção de câmeras CFTV, alarmes, sensores e cercas elétricas, "
                    + "com acesso configurado no celular.";
            case "montador de móveis":
                return "Montagem e desmontagem de guarda-roupas, armários, camas, racks e móveis planejados "
                    + "com nivelamento preciso e cuidado no acabamento.";
            case "marceneiro":
                return "Conserto e ajuste de portas, gavetas, dobradiças, armários e móveis sob medida "
                    + "com acabamento limpo e resistente.";
            case "serralheiro":
                return "Soldas, reparos e fabricação de portões, grades, corrimãos e estruturas metálicas "
                    + "com foco em resistência e segurança.";
            case "vidraceiro":
                return "Instalação e manutenção de box de banheiro, janelas, portas de vidro temperado e espelhos "
                    + "com vedação segura e acabamento fino.";
            case "gesseiro / drywall":
                return "Instalação e reparo de forros, paredes em drywall, sancas e molduras de gesso "
                    + "com nivelamento limpo e pronto para pintura.";
            case "azulejista":
                return "Assentamento e reparo de pisos, porcelanatos, azulejos e rejuntes em cozinhas, banheiros e áreas externas "
                    + "com alinhamento preciso.";
            case "redes de proteção e persianas":
                return "Instalação de redes de proteção para janelas e sacadas, além de cortinas e persianas "
                    + "com fixação reforçada para crianças e pets.";
            case "higienização de estofados":
                return "Limpeza profunda e impermeabilização de sofás, colchões, poltronas e tapetes "
                    + "para remover manchas, odores e ácaros.";
            case "limpeza de caixa d'água":
                return "Lavagem, esgotamento e desinfecção de caixas d'água e reservatórios "
                    + "seguindo boas práticas de higiene para água limpa e segura.";
            case "limpeza pós-obra":
                return "Limpeza pesada após reformas e construções, removendo respingos de tinta, cimento, rejunte e poeira fina "
                    + "para deixar o imóvel pronto para uso.";
            case "jardineiro e podador":
                return "Corte de grama, poda de árvores e arbustos, limpeza de quintal e manutenção de jardins "
                    + "com recolhimento dos resíduos.";
            case "técnico de informática e wi-fi":
                return "Formatação, manutenção de computadores e notebooks, melhoria de sinal Wi-Fi e configuração de roteadores "
                    + "com explicação clara do serviço.";
            case "técnico de celular":
                return "Troca de tela, bateria, conector de carga e diagnóstico de smartphones e tablets "
                    + "com peças de qualidade e transparência.";
            case "frete e mudanças":
                return "Transporte de móveis, eletrodomésticos, carretos rápidos e mudanças completas "
                    + "com cuidado na carga, proteção e pontualidade.";
            case "mecânico / socorro automotivo":
                return "Atendimento rápido para panes elétricas, bateria descarregada, revisões e pequenos reparos automotivos "
                    + "com diagnóstico honesto.";
            case "costureira":
                return "Bainhas, ajustes de roupas, troca de zíperes, reparos em peças delicadas e costura sob medida "
                    + "com acabamento caprichado.";
            case "churrasqueiro":
                return "Preparo completo de churrascos para confraternizações e eventos em casa, "
                    + "cuidando do ponto das carnes, organização e limpeza da churrasqueira.";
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

    // A página manda o nome já pronto ("Todo o Distrito Federal", "Taguatinga (toda a região), Águas Claras"):
    // fica como veio. Só um nome técnico (ex.: AGUAS_CLARAS) vira nome de verdade.
    private String nomeDaRegiao(String valor) {
        if (valor == null || valor.isBlank()) return "";
        String v = valor.trim().replaceAll("\\s+", " ");
        if (!v.matches("[A-Z0-9_]+")) return v;
        try {
            return Prestador.RegiaoAtendimento.valueOf(v).getLabel();
        } catch (IllegalArgumentException e) {
            return formatarNome(v);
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
