package com.gefinx.backend.usuarios.interfaces.web.dto;

import java.util.List;

/** Os códigos em claro. É a única resposta que os traz: depois, só se sabe quantos restam. */
public record RespostaCodigosGerados(List<String> codigos) {
}
