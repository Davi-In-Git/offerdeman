package com.offerdeman.exception;

/**
 * Texto recusado pelo filtro anti-ofensas/palavrões: devolve HTTP 400 com {@code codigo = "CONTEUDO_OFENSIVO"}
 * para o chat e os formulários exibirem um aviso imediato ao usuário.
 */
public class ConteudoOfensivoException extends RuntimeException {

    public static final String CODIGO = "CONTEUDO_OFENSIVO";

    public ConteudoOfensivoException(String message) {
        super(message);
    }
}
