package com.gefinx.backend.usuarios.dominio;

import org.junit.jupiter.api.Test;

import java.security.SecureRandom;
import java.util.HashSet;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class CodigosDeRecuperacaoTest {

    @Test
    void geraDezCodigosDiferentesEmTresBlocosDeQuatro() {
        List<String> codigos = CodigosDeRecuperacao.gerar(new SecureRandom());

        assertThat(codigos).hasSize(CodigosDeRecuperacao.QUANTIDADE).doesNotHaveDuplicates();
        assertThat(codigos).allMatch(codigo -> codigo.matches("^[2-9A-HJKMNP-Z]{4}-[2-9A-HJKMNP-Z]{4}-[2-9A-HJKMNP-Z]{4}$"));
    }

    @Test
    void oAlfabetoDeixaDeForaOQueSeConfundeAoCopiar() {
        assertThat(CodigosDeRecuperacao.ALFABETO).hasSize(31).doesNotContain("0", "O", "1", "I", "L");
    }

    /** Muitos conjuntos, e nenhum código repetido entre eles: o sorteio não está viciado. */
    @Test
    void conjuntosSeguidosNaoSeRepetem() {
        var aleatorio = new SecureRandom();
        var vistos = new HashSet<String>();
        for (int i = 0; i < 200; i++) {
            vistos.addAll(CodigosDeRecuperacao.gerar(aleatorio));
        }
        assertThat(vistos).hasSize(200 * CodigosDeRecuperacao.QUANTIDADE);
    }

    @Test
    void aLeituraAceitaMinusculasEspacosEHifensEmQualquerLugar() {
        assertThat(CodigosDeRecuperacao.normalizar("K7QM-2XHD-9PNC")).isEqualTo("K7QM2XHD9PNC");
        assertThat(CodigosDeRecuperacao.normalizar("k7qm2xhd9pnc")).isEqualTo("K7QM2XHD9PNC");
        assertThat(CodigosDeRecuperacao.normalizar("  k7q m-2xhd -9pn c ")).isEqualTo("K7QM2XHD9PNC");
    }

    @Test
    void textoQueNaoPodeSerUmCodigoNaoSeNormaliza() {
        assertThat(CodigosDeRecuperacao.normalizar(null)).isNull();
        assertThat(CodigosDeRecuperacao.normalizar("")).isNull();
        assertThat(CodigosDeRecuperacao.normalizar("K7QM-2XHD-9PN")).as("curto").isNull();
        assertThat(CodigosDeRecuperacao.normalizar("K7QM-2XHD-9PNCA")).as("longo").isNull();
        assertThat(CodigosDeRecuperacao.normalizar("K7QM-2XHD-9PN0")).as("zero").isNull();
        assertThat(CodigosDeRecuperacao.normalizar("K7QM-2XHD-9PNÇ")).as("fora do alfabeto").isNull();
    }

    @Test
    void oQueSeGeraSeLeDeVolta() {
        for (String codigo : CodigosDeRecuperacao.gerar(new SecureRandom())) {
            assertThat(CodigosDeRecuperacao.formatar(CodigosDeRecuperacao.normalizar(codigo))).isEqualTo(codigo);
        }
    }
}
