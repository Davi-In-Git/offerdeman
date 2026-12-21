package com.offerdeman.dto;

import lombok.*;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PrestadorRequestDTO {

    private String categoria;

    // Onde o prestador atende. Se qualquer um dos três vier preenchido, as áreas são substituídas
    // pelo conjunto enviado (o front sempre manda os três juntos).
    private Boolean atendeTodoDf;

    // Chaves de regiões inteiras (ex.: "TAGUATINGA"), vindas de GET /api/regioes (grupoKey)
    private List<String> regioesInteiras;

    // Locais específicos (ex.: "SAMAMBAIA_SUL"), vindos de GET /api/regioes (value)
    private List<String> locais;

    @Size(max = 9, message = "CEP deve ter no máximo 9 caracteres")
    private String cep;

    @Size(max = 200, message = "Endereço deve ter no máximo 200 caracteres")
    private String logradouro;

    @Size(max = 2000, message = "Descrição deve ter no máximo 2000 caracteres")
    private String descricao;

    // Só aceita o caminho devolvido por POST /api/upload (a foto entra em <img src> nas telas)
    @Pattern(regexp = "^(/uploads/[A-Za-z0-9._-]{1,200})?$", message = "Foto inválida: envie a imagem pelo upload")
    private String fotoPerfil;

    // Preço de referência. O front sempre manda os três juntos: sem precoBase (mas com a observação,
    // mesmo vazia) o preço é apagado; com precoBase a unidade é obrigatória.
    @DecimalMin(value = "0.01", message = "O preço deve ser maior que zero")
    @DecimalMax(value = "100000", message = "O preço deve ser no máximo R$ 100.000")
    @Digits(integer = 6, fraction = 2, message = "Use no máximo 2 casas decimais no preço")
    private BigDecimal precoBase;

    // Valor de GET /api/unidades-preco (ex.: "DIARIA")
    private String unidadePreco;

    @Size(max = 200, message = "A observação do preço deve ter no máximo 200 caracteres")
    private String observacaoPreco;

    private Boolean ativo;
}
