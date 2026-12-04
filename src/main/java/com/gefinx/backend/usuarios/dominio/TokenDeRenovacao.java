package com.gefinx.backend.usuarios.dominio;

import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Um token de renovação já emitido, como o banco o guarda: pelo hash, nunca em claro.
 *
 * <p>O JWT autentica cada requisição e dura minutos. Este token dura semanas, fica num cookie
 * {@code HttpOnly} e serve só para emitir um JWT novo. Cada uso o troca por outro (rotação), e o
 * usado fica marcado em {@link #substituidoEm}: se ele voltar, alguém o copiou.
 *
 * @param sessao           o login de onde o token descende; todos os tokens dele a compartilham
 * @param sessaoIniciadaEm o instante do login, de onde conta o teto da sessão
 * @param expiraEm         já com o teto aplicado — ver {@link #prazo}
 * @param substituidoEm    quando foi trocado por outro; nulo enquanto é o token atual da sessão
 */
public record TokenDeRenovacao(
    String hash,
    Long usuarioId,
    UUID sessao,
    Instant sessaoIniciadaEm,
    Instant emitidoEm,
    Instant expiraEm,
    Instant substituidoEm
) {

    /**
     * Quanto tempo depois da troca um token usado ainda é tratado como corrida, e não como cópia.
     *
     * <p>Duas abas abertas dividem o mesmo cookie. Quando as duas renovam ao mesmo tempo, a
     * segunda chega com o token que a primeira acabou de trocar. Sem esta folga, isso pareceria
     * roubo e derrubaria a sessão de quem só tinha duas abas abertas. Dentro dela, a resposta é
     * "tente de novo", sem token algum: quem copiou o token não ganha nada por chegar rápido.
     */
    public static final Duration TOLERANCIA_DE_CONCORRENCIA = Duration.ofSeconds(30);

    public enum Situacao {
        /** Pode renovar. */
        VALIDO,
        /** Passou do prazo, por inatividade ou pelo teto da sessão. */
        EXPIRADO,
        /** Acabou de ser trocado por outro: outra aba renovou ao mesmo tempo. */
        CONCORRENTE,
        /** Foi trocado há mais tempo do que a tolerância: o token foi copiado. */
        REUSADO
    }

    public TokenDeRenovacao {
        Objects.requireNonNull(hash, "hash");
        Objects.requireNonNull(usuarioId, "usuarioId");
        Objects.requireNonNull(sessao, "sessao");
        Objects.requireNonNull(sessaoIniciadaEm, "sessaoIniciadaEm");
        Objects.requireNonNull(emitidoEm, "emitidoEm");
        Objects.requireNonNull(expiraEm, "expiraEm");
    }

    /**
     * O prazo de um token emitido agora: o que vier primeiro entre a inatividade, contada da
     * emissão, e o teto, contado do login.
     *
     * <p>A inatividade é deslizante, porque cada renovação emite um token novo com prazo novo. O
     * teto não desliza: sem ele, uma sessão copiada e usada com frequência não acabaria nunca.
     */
    public static Instant prazo(Instant sessaoIniciadaEm, Instant emitidoEm, Duration inatividade, Duration teto) {
        Instant porInatividade = emitidoEm.plus(inatividade);
        Instant peloTeto = sessaoIniciadaEm.plus(teto);
        return porInatividade.isBefore(peloTeto) ? porInatividade : peloTeto;
    }

    /**
     * A troca é conferida antes do prazo de propósito: um token copiado que reaparece é sinal de
     * roubo mesmo que já tenha vencido, e a resposta a isso é encerrar a sessão de onde ele veio.
     */
    public Situacao situacaoEm(Instant agora) {
        if (substituidoEm != null) {
            boolean dentroDaTolerancia = !agora.isAfter(substituidoEm.plus(TOLERANCIA_DE_CONCORRENCIA));
            return dentroDaTolerancia ? Situacao.CONCORRENTE : Situacao.REUSADO;
        }
        return agora.isBefore(expiraEm) ? Situacao.VALIDO : Situacao.EXPIRADO;
    }
}
