package com.offerdeman.exception;

import java.util.List;

/**
 * A pessoa está logada, mas ainda falta preencher dados obrigatórios do papel dela (CadastroService).
 * Vira HTTP 409 com {@code codigo = CADASTRO_INCOMPLETO}. Nunca use 403 aqui: o apiRequest (js/api.js)
 * entende 401/403 como sessão expirada e desloga a pessoa.
 */
public class CadastroIncompletoException extends BusinessException {

    public static final String CODIGO = "CADASTRO_INCOMPLETO";

    private final List<String> pendencias;

    public CadastroIncompletoException(List<String> pendencias) {
        super("Conclua seu cadastro para continuar. Falta informar: " + String.join(", ", pendencias) + ".");
        this.pendencias = List.copyOf(pendencias);
    }

    public List<String> getPendencias() {
        return pendencias;
    }
}
