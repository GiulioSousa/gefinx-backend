package com.gefinx.backend.planejamento.dominio;

import java.time.YearMonth;
import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * O que o dízimo guarda: desde quando vale, quais categorias descontam e quais transações são
 * frações pagas. O valor de cada mês não está aqui — é calculado a cada leitura.
 */
public interface RepositorioDizimo {

    /** O mês de início; vazio quando o dízimo não está ativo. */
    Optional<YearMonth> inicio(Long usuarioId);

    /** Ativa, ou troca o início. Nulo desativa, e as frações e categorias ficam guardadas. */
    void definirInicio(Long usuarioId, YearMonth inicio);

    Set<Long> categoriasDeduzidas(Long usuarioId);

    /** Troca a lista inteira: a tela manda a escolha completa, e não uma diferença. */
    void substituirCategoriasDeduzidas(Long usuarioId, Set<Long> categoriaIds);

    void registrarPagamento(Long usuarioId, Long transacaoId, YearMonth mes);

    /** Cada fração paga, pelo id da transação, com o mês a que pertence. */
    Map<Long, YearMonth> pagamentos(Long usuarioId);

    /** Os ids, entre os informados, que são frações do dízimo. */
    Set<Long> filtrarPagamentos(Long usuarioId, Collection<Long> transacaoIds);
}
