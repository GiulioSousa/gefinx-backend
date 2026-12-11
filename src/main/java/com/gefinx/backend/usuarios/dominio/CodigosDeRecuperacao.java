package com.gefinx.backend.usuarios.dominio;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * As regras do texto de um código de recuperação: como nasce, como se escreve e como se lê de volta.
 *
 * <p><b>O alfabeto deixa de fora o que se confunde ao copiar à mão</b>: 0 e O, 1, I e L. Sobram 31
 * símbolos, e doze deles dão cerca de 59 bits por código. É o que dispensa uma trava por conta na
 * recuperação: nem milhares de endereços, cada um no próprio limite, chegam perto de acertar um.
 *
 * <p>Escrito em três blocos de quatro ({@code K7QM-2XHD-9PNC}), para ler e digitar. Na volta, a
 * leitura aceita minúsculas, espaços e hífens em qualquer lugar: o que conta são os doze símbolos.
 */
public final class CodigosDeRecuperacao {

    public static final int QUANTIDADE = 10;
    public static final int SIMBOLOS = 12;

    /** Quando restarem estes ou menos, a tela sugere gerar um conjunto novo. */
    public static final int POUCOS = 2;

    static final String ALFABETO = "23456789ABCDEFGHJKMNPQRSTUVWXYZ";

    private static final int TAMANHO_DO_BLOCO = 4;

    private CodigosDeRecuperacao() {
    }

    /**
     * Um conjunto novo, já na forma de exibição. Repetições dentro do conjunto são descartadas,
     * embora a chance delas seja desprezível: dois códigos iguais virariam um só no banco.
     */
    public static List<String> gerar(SecureRandom aleatorio) {
        Set<String> codigos = new LinkedHashSet<>();
        while (codigos.size() < QUANTIDADE) {
            StringBuilder simbolos = new StringBuilder(SIMBOLOS);
            for (int i = 0; i < SIMBOLOS; i++) {
                simbolos.append(ALFABETO.charAt(aleatorio.nextInt(ALFABETO.length())));
            }
            codigos.add(formatar(simbolos.toString()));
        }
        return new ArrayList<>(codigos);
    }

    /**
     * Os doze símbolos, em maiúsculas e sem separadores, ou {@code null} se o texto não for um
     * código possível. É desta forma que o hash é calculado, na geração e na recuperação.
     */
    public static String normalizar(String digitado) {
        if (digitado == null) {
            return null;
        }
        String simbolos = digitado.replaceAll("[\\s-]", "").toUpperCase(Locale.ROOT);
        if (simbolos.length() != SIMBOLOS) {
            return null;
        }
        for (int i = 0; i < simbolos.length(); i++) {
            if (ALFABETO.indexOf(simbolos.charAt(i)) < 0) {
                return null;
            }
        }
        return simbolos;
    }

    static String formatar(String simbolos) {
        StringBuilder formatado = new StringBuilder();
        for (int i = 0; i < simbolos.length(); i += TAMANHO_DO_BLOCO) {
            if (i > 0) {
                formatado.append('-');
            }
            formatado.append(simbolos, i, i + TAMANHO_DO_BLOCO);
        }
        return formatado.toString();
    }
}
