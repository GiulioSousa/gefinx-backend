package com.gefinx.backend.planejamento.interfaces.web.dto;

import com.gefinx.backend.planejamento.dominio.CompromissoDoPlano;
import com.gefinx.backend.planejamento.dominio.DespesaPlanejada;
import com.gefinx.backend.planejamento.dominio.DizimoDoMes;
import com.gefinx.backend.planejamento.dominio.PlanoDePagamento;
import com.gefinx.backend.planejamento.dominio.Recorrencia;
import com.gefinx.backend.planejamento.dominio.SituacaoDaDespesa;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * O plano do dia. {@code hoje} vai junto porque é o servidor quem decide o dia, pelo fuso
 * configurado, e a tela precisa dele para dizer "vence em 3 dias" sem arriscar discordar.
 *
 * <p>{@code metaDiaria} é zero quando não há o que ganhar, e {@code prazoDecisivo} nulo. Dela,
 * {@code pendente} é a parte que entra inteira, o que falta das atrasadas e das sem dia de
 * trabalho até o prazo; o resto é o maior {@code porDia}, que já desconta o pendente. O
 * {@code porDia} de um item é nulo quando ele não tem dias por onde dividir — coberto,
 * atrasado, ou sem dia de trabalho até o prazo.
 *
 * <p>A meta acompanha cada lançamento, e inclui o {@code custoDiario.porDia}: a soma das médias das
 * categorias escolhidas nos 30 dias até ontem, cada uma pelos dias em que houve gasto nela. {@code custoDiario} é nulo quando nenhuma foi escolhida.
 * {@code receitasDeHoje} é a soma das receitas do dia, sem descontar despesas.
 *
 * <p>{@code folgaDeHoje} é o motivo de hoje não contar — "Domingo", o nome do feriado, a
 * descrição do período —, e nulo quando hoje é dia de trabalho.
 *
 * <p><b>O dízimo</b> aparece em dois lugares. Em {@code itens}, cada mês com restante, com
 * {@code id} nulo e {@code dizimo} com o mês ("2026-12"): vem à frente das despesas, é o
 * primeiro a ser coberto pelo saldo, e o {@code porDia} dele é sempre nulo, porque ele não tem
 * meta própria. Em {@code dizimos}, o detalhe do mês de hoje, quitado ou não, com a conta inteira
 * e as frações pagas. Vazio quando o dízimo não está ativo. Só o mês de hoje aparece: o que um
 * mês deixa de pagar passa para o seguinte, e chega ao de hoje como {@code anterior}.
 */
public record RespostaPlanejamento(
    LocalDate hoje,
    BigDecimal saldoAtual,
    BigDecimal receitasDeHoje,
    BigDecimal metaDiaria,
    BigDecimal pendente,
    CustoDiario custoDiario,
    LocalDate prazoDecisivo,
    String folgaDeHoje,
    List<Item> itens,
    List<Dizimo> dizimos
) {

    /** {@code categorias} vem da maior média para a menor, cada uma pelos dias em que houve gasto nela. */
    public record CustoDiario(
        LocalDate inicio,
        LocalDate fim,
        BigDecimal total,
        BigDecimal porDia,
        List<MediaDaCategoria> categorias
    ) {
    }

    public record MediaDaCategoria(Long categoriaId, BigDecimal total, int diasComGasto, BigDecimal porDia) {
    }

    public record Item(
        Long id,
        String descricao,
        BigDecimal valor,
        LocalDate prazo,
        Recorrencia recorrencia,
        Integer parcela,
        Integer totalDeParcelas,
        List<Long> etiquetaIds,
        String dizimo,
        BigDecimal acumulado,
        BigDecimal falta,
        int diasDeTrabalho,
        BigDecimal porDia,
        SituacaoDaDespesa situacao
    ) {
    }

    /**
     * Um mês de dízimo: receitas − deduções = base, e 10% dela é o devido. O {@code restante} é o
     * devido mais o {@code anterior}, o que os meses passados deixaram de pagar, menos o pago.
     */
    public record Dizimo(
        String mes,
        String descricao,
        LocalDate prazo,
        BigDecimal receitas,
        BigDecimal deducoes,
        BigDecimal base,
        BigDecimal devido,
        BigDecimal anterior,
        BigDecimal pago,
        BigDecimal restante,
        List<Fracao> pagamentos
    ) {
    }

    public record Fracao(Long transacaoId, BigDecimal valor, LocalDate data, String conta, String categoria) {
    }

    public static RespostaPlanejamento apartirDoPlano(PlanoDePagamento plano) {
        return new RespostaPlanejamento(
            plano.hoje(),
            plano.saldoAtual(),
            plano.receitasDeHoje(),
            plano.metaDiaria(),
            plano.pendente(),
            plano.custoDiario() == null ? null : new CustoDiario(
                plano.custoDiario().inicio(),
                plano.custoDiario().fim(),
                plano.custoDiario().total(),
                plano.custoDiario().porDia(),
                plano.custoDiario().categorias().stream()
                    .map(media -> new MediaDaCategoria(
                        media.categoriaId(), media.total(), media.diasComGasto(), media.porDia()))
                    .toList()
            ),
            plano.prazoDecisivo(),
            plano.folgaDeHoje(),
            plano.itens().stream().map(RespostaPlanejamento::item).toList(),
            plano.dizimos().stream().map(RespostaPlanejamento::dizimo).toList()
        );
    }

    private static Item item(PlanoDePagamento.ItemDoPlano item) {
        CompromissoDoPlano compromisso = item.despesa();
        DespesaPlanejada despesa = compromisso instanceof DespesaPlanejada planejada ? planejada : null;
        DizimoDoMes dizimo = compromisso instanceof DizimoDoMes doMes ? doMes : null;
        return new Item(
            compromisso.getId(),
            compromisso.getDescricao(),
            compromisso.getValor(),
            compromisso.getPrazo(),
            despesa == null ? null : despesa.getRecorrencia(),
            despesa == null ? null : despesa.getParcela(),
            despesa == null ? null : despesa.getTotalDeParcelas(),
            despesa == null ? List.of() : despesa.getEtiquetaIds(),
            dizimo == null ? null : dizimo.mes().toString(),
            item.acumulado(),
            item.falta(),
            item.diasDeTrabalho(),
            item.porDia(),
            item.situacao()
        );
    }

    private static Dizimo dizimo(DizimoDoMes dizimo) {
        return new Dizimo(
            dizimo.mes().toString(),
            dizimo.getDescricao(),
            dizimo.getPrazo(),
            dizimo.receitas(),
            dizimo.deducoes(),
            dizimo.base(),
            dizimo.devido(),
            dizimo.anterior(),
            dizimo.pago(),
            dizimo.restante(),
            dizimo.pagamentos().stream()
                .map(fracao -> new Fracao(
                    fracao.transacaoId(), fracao.valor(), fracao.data(), fracao.conta(), fracao.categoria()))
                .toList()
        );
    }
}
