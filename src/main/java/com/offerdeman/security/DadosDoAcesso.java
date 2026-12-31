package com.offerdeman.security;

import java.util.UUID;

/** De onde veio um login. localizacao nula = não dá para saber. */
public record DadosDoAcesso(UUID aparelhoId, String userAgent, String localizacao) {

    /** Login sem requisição do navegador (testes e chamadas internas). */
    public static DadosDoAcesso desconhecido() {
        return new DadosDoAcesso(UUID.randomUUID(), null, null);
    }
}
