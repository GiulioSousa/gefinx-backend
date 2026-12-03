package com.gefinx.backend.planejamento.dominio;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * O que disputa o saldo no {@link PlanoDePagamento}: um valor a pagar até um prazo. A despesa
 * planejada é um; o dízimo do mês, calculado e não guardado, é outro.
 *
 * <p>{@code getId} só desempata dois prazos iguais, e pode ser nulo: o dízimo não tem id. Ele vai
 * à frente de todas as despesas, qualquer que seja o prazo.
 */
public interface CompromissoDoPlano {

    Long getId();

    String getDescricao();

    BigDecimal getValor();

    LocalDate getPrazo();
}
