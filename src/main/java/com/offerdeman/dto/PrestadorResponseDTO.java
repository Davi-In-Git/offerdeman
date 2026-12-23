package com.offerdeman.dto;

import lombok.*;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PrestadorResponseDTO {

    private UUID id;
    private UUID usuarioId;
    private String usuarioNome;
    private String categoria;
    private String categoriaLabel;

    // Áreas de atendimento, como foram escolhidas (para preencher o formulário de edição)
    private boolean atendeTodoDf;
    private List<String> regioesInteiras;
    private List<String> locais;
    // ...e em texto pronto para mostrar: lista completa e versão curta para cards
    private List<String> areasAtendimento;
    private String areasResumo;

    private String cep;
    private String logradouro;
    private String descricao;
    private String fotoPerfil;

    // Preço de referência como foi informado (para o formulário e a ordenação)...
    private BigDecimal precoBase;
    private String unidadePreco;
    private String unidadePrecoLabel;
    private String observacaoPreco;
    // ...e em texto pronto para os cards: "A partir de R$ 180/diária" (null se não informou)
    private String precoResumo;

    private boolean ativo;
    private boolean verificado;
    // false = falta dado obrigatório: não aparece nas buscas nem pode ser contratado
    private boolean cadastroCompleto;
    private Double mediaAvaliacoes;
    private Integer totalAvaliacoes;
    private Integer tempoMedioRespostaMinutos;

    // "Compareceu a 18 de 19 serviços": informação pública, não punição
    private long servicosComparecidos;
    private long servicosRegistrados;
}
