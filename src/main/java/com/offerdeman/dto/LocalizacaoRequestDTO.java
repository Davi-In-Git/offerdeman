package com.offerdeman.dto;

import jakarta.validation.constraints.NotNull;

/** Posição informada pelo aparelho, com a permissão da pessoa. Serve só para achar a região: não é guardada. */
public record LocalizacaoRequestDTO(@NotNull Double latitude, @NotNull Double longitude, @NotNull Double precisaoMetros) {
}
