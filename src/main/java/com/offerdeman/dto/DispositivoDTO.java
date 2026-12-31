package com.offerdeman.dto;

import com.offerdeman.model.SessaoDispositivo;

import java.time.Instant;
import java.util.UUID;

/** Uma linha de "Meus dispositivos". id = a sessão mais recente do aparelho, usada para encerrar. */
public record DispositivoDTO(UUID id, SessaoDispositivo.Tipo tipo, String sistema, String navegador,
                             String localizacao, String regiao, Instant ultimoAcesso, boolean ativa, boolean atual) {
}
