package com.offerdeman.dto;

import lombok.*;

import javax.validation.constraints.Size;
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

    private String cep;

    private String logradouro;

    @Size(max = 2000, message = "Descrição deve ter no máximo 2000 caracteres")
    private String descricao;

    @Size(max = 500, message = "URL da foto deve ter no máximo 500 caracteres")
    private String fotoPerfil;

    private Boolean ativo;
}
