package com.gefinx.backend.usuarios.interfaces.web.dto;

import jakarta.validation.constraints.NotBlank;

/** A senha da conta, sem a política: é a atual, e só é conferida. */
public record RequisicaoGerarCodigos(@NotBlank(message = "A senha é obrigatória") String senha) {
}
