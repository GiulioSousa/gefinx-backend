package com.gefinx.backend.usuarios.aplicacao;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/**
 * O hash dos segredos aleatórios que o sistema entrega: o token de renovação e os códigos de
 * recuperação. SHA-256, sem sal e sem custo, ao contrário da senha. A senha precisa de BCrypt
 * porque é escolhida por gente e cabe num dicionário; estes segredos são sorteados, e não há
 * dicionário que os alcance. Um hash rápido também deixa buscá-los pelo índice.
 */
final class ResumoSha256 {

    private ResumoSha256() {
    }

    /** Em hexadecimal minúsculo, 64 caracteres: o formato que as tabelas conferem. */
    static String de(String texto) {
        try {
            byte[] resumo = MessageDigest.getInstance("SHA-256").digest(texto.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(resumo);
        } catch (NoSuchAlgorithmException excecao) {
            throw new IllegalStateException("SHA-256 indisponível na JVM", excecao);
        }
    }
}
