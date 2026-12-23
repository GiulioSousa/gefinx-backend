package com.gefinx.backend.planejamento.dominio;

import com.gefinx.backend.planejamento.dominio.excecoes.ParcelasRecusadasException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Objects;

/**
 * Um pagamento que ainda vai acontecer: quanto e até quando. Não é transação — não mexe no
 * saldo. Vira transação quando é paga, e aí sai do planejamento, para que o saldo continue
 * vindo de uma fonte só.
 *
 * <p>Paga é a que tem {@code transacaoId}: a transação é a prova do pagamento. Excluí-la
 * desfaz a ligação no banco, e a despesa volta ao planejamento.
 *
 * <p>Com {@code recorrencia}, ela é uma ocorrência de uma despesa que se repete, e paga — ou
 * dentro dos {@link #DIAS_A_FRENTE} do plano — gera a seguinte ({@link #proxima()}). {@code diaDoVencimento} é a âncora do mensal — ver a V14 — e
 * {@code anteriorId}, a ocorrência que a gerou.
 *
 * <p>A que se repete pode ter fim: um {@link Parcelamento}. Cada ocorrência leva o seu número, a
 * seguinte nasce com o próximo, e a última não gera outra. Sem parcelamento, a série não acaba.
 *
 * <p>As {@link Etiquetas} passam para a ocorrência seguinte como o resto, e não mudam conta nenhuma.
 *
 * <p>Nasce por {@link #nova}, volta do banco por {@link #reconstituida()}, e cada mudança é uma
 * cópia com o que mudou. As três passam pelo mesmo construtor, que confere o que depende de mais
 * de um campo.
 */
public class DespesaPlanejada implements CompromissoDoPlano {

    /**
     * Quantos dias à frente o plano mostra de cada série recorrente: todas as ocorrências que
     * vencem até lá. Um mês de contas à vista, e a meta diária contando com elas.
     */
    public static final int DIAS_A_FRENTE = 30;

    private final Long id;
    private final String descricao;
    private final BigDecimal valor;
    private final LocalDate prazo;
    private final Long usuarioId;
    private final Long transacaoId;
    private final Recorrencia recorrencia;
    private final Integer diaDoVencimento;
    private final Long anteriorId;
    private final Parcelamento parcelamento;
    private final Etiquetas etiquetas;

    private DespesaPlanejada(Montagem montagem) {
        if (montagem.parcelamento != null && montagem.recorrencia == null) {
            throw new ParcelasRecusadasException("recorrencia", "Só a despesa que se repete tem parcelas");
        }
        this.id = montagem.id;
        this.descricao = montagem.descricao;
        this.valor = montagem.valor;
        this.prazo = montagem.prazo;
        this.usuarioId = montagem.usuarioId;
        this.transacaoId = montagem.transacaoId;
        this.recorrencia = montagem.recorrencia;
        this.diaDoVencimento = montagem.diaDoVencimento;
        this.anteriorId = montagem.anteriorId;
        this.parcelamento = montagem.parcelamento;
        this.etiquetas = montagem.etiquetas == null ? Etiquetas.NENHUMA : montagem.etiquetas;
    }

    /**
     * Uma despesa que acaba de ser cadastrada. O dia do prazo vira a âncora do mensal: quem
     * cadastra no dia 31 quer o 31.
     */
    public static DespesaPlanejada nova(
        String descricao,
        BigDecimal valor,
        LocalDate prazo,
        Long usuarioId,
        Recorrencia recorrencia,
        Parcelamento parcelamento,
        Etiquetas etiquetas
    ) {
        return reconstituida()
            .descricao(descricao)
            .valor(valor)
            .prazo(prazo)
            .usuarioId(usuarioId)
            .recorrencia(recorrencia)
            .diaDoVencimento(ancora(recorrencia, prazo))
            .parcelamento(parcelamento)
            .etiquetas(etiquetas)
            .criar();
    }

    /**
     * Uma despesa com o estado que já tinha: a que volta do banco. Também é por aqui que os
     * testes montam o cenário que precisam.
     */
    public static Montagem reconstituida() {
        return new Montagem();
    }

    /**
     * Os dados novos, mantidos a ligação com a anterior e o pagamento. A âncora só muda se o
     * prazo mudar: editar só o valor de uma ocorrência ajustada para 28/02 não pode trocar o 31
     * da série pelo 28.
     */
    public DespesaPlanejada editada(
        String novaDescricao,
        BigDecimal novoValor,
        LocalDate novoPrazo,
        Recorrencia novaRecorrencia,
        Parcelamento novoParcelamento,
        Etiquetas novasEtiquetas
    ) {
        Integer novoDia = novaRecorrencia == Recorrencia.MENSAL && novoPrazo.equals(prazo) && diaDoVencimento != null
            ? diaDoVencimento
            : ancora(novaRecorrencia, novoPrazo);
        return copia()
            .descricao(novaDescricao)
            .valor(novoValor)
            .prazo(novoPrazo)
            .recorrencia(novaRecorrencia)
            .diaDoVencimento(novoDia)
            .parcelamento(novoParcelamento)
            .etiquetas(novasEtiquetas)
            .criar();
    }

    /**
     * Esta ocorrência com a mudança que outra da mesma série sofreu, de {@code antes} para
     * {@code depois}: descrição, valor, repetição e etiquetas vêm de {@code depois}. Um prazo mudado
     * desloca este do mesmo jeito — na semanal, o mesmo número de dias; na mensal, o novo dia
     * do mês, que vira a âncora e cai no último dia dos meses que não o têm.
     *
     * <p>As parcelas não vêm daqui: o número de cada ocorrência depende da posição dela na
     * série, e quem a conhece é quem percorre a série ({@link #comParcelas}). Sem repetição,
     * elas saem.
     */
    public DespesaPlanejada editadaComo(DespesaPlanejada antes, DespesaPlanejada depois) {
        LocalDate novoPrazo = prazo;
        if (!antes.prazo.equals(depois.prazo)) {
            YearMonth mes = YearMonth.from(prazo);
            novoPrazo = antes.recorrencia == Recorrencia.MENSAL
                ? mes.atDay(Math.min(depois.prazo.getDayOfMonth(), mes.lengthOfMonth()))
                : prazo.plusDays(ChronoUnit.DAYS.between(antes.prazo, depois.prazo));
        }
        Integer novoDia = depois.recorrencia != Recorrencia.MENSAL
            ? null
            : antes.recorrencia == Recorrencia.MENSAL ? depois.diaDoVencimento : novoPrazo.getDayOfMonth();
        return copia()
            .descricao(depois.descricao)
            .valor(depois.valor)
            .prazo(novoPrazo)
            .recorrencia(depois.recorrencia)
            .diaDoVencimento(novoDia)
            .parcelamento(depois.recorrencia == null ? null : parcelamento)
            .etiquetas(depois.etiquetas)
            .criar();
    }

    /** A mesma ocorrência com outra numeração — ou sem nenhuma, com os dois nulos. */
    public DespesaPlanejada comParcelas(Integer novaParcela, Integer novoTotalDeParcelas) {
        return copia().parcelamento(Parcelamento.de(novaParcela, novoTotalDeParcelas)).criar();
    }

    /**
     * A série termina nesta: a parcela vira a última. É como se encerra uma parcelada quando a
     * seguinte é excluída sozinha — sem isso, ela nasceria de novo na leitura seguinte.
     */
    public DespesaPlanejada comoUltimaParcela() {
        return copia().parcelamento(parcelamento == null ? null : parcelamento.comoUltima()).criar();
    }

    public DespesaPlanejada pagaCom(Long novaTransacaoId) {
        return copia().transacaoId(novaTransacaoId).criar();
    }

    /**
     * A ocorrência seguinte: mesma descrição, mesmas etiquetas, mesmo valor — que se edita se a conta vier
     * diferente —, e o prazo um período adiante. Na parcelada, com o número seguinte. Só existe
     * para a que se repete e não é a última parcela.
     */
    public DespesaPlanejada proxima() {
        if (!temProxima()) {
            throw new IllegalStateException("Esta ocorrência não tem seguinte: não se repete, ou é a última parcela");
        }
        return copia()
            .id(null)
            .prazo(recorrencia.proximoPrazo(prazo, diaDoVencimento))
            .transacaoId(null)
            .anteriorId(id)
            .parcelamento(parcelamento == null ? null : parcelamento.seguinte())
            .criar();
    }

    /** De volta às pendentes, com tudo o mais como estava. */
    public DespesaPlanejada semPagamento() {
        return pagaCom(null);
    }

    /**
     * A mesma ocorrência, presa a outra anterior. É como a série pula uma ocorrência excluída: a
     * seguinte passa a vir da anterior dela, e a anterior não fica sem sucessora — o que a faria
     * gerar de novo a que saiu.
     */
    public DespesaPlanejada ligadaA(Long novoAnteriorId) {
        return copia().anteriorId(novoAnteriorId).criar();
    }

    /** A série acaba nesta: nem paga, nem atrasada, ela gera a seguinte. */
    public DespesaPlanejada semRecorrencia() {
        return copia().recorrencia(null).diaDoVencimento(null).parcelamento(null).criar();
    }

    /**
     * Se o plano a mostra, contando de {@code hoje}: vence até {@link #DIAS_A_FRENTE} dias
     * adiante — as atrasadas inclusive.
     */
    public boolean entraNoPlanoEm(LocalDate hoje) {
        return !prazo.isAfter(hoje.plusDays(DIAS_A_FRENTE));
    }

    /** Se a ocorrência seguinte a esta já tem lugar no plano de {@code hoje}. */
    public boolean temAProximaNoPlanoEm(LocalDate hoje) {
        return temProxima() && proxima().entraNoPlanoEm(hoje);
    }

    /**
     * Se {@code sucessora} está como {@link #proxima()} a gerou: mesma descrição, valor, prazo,
     * repetição, parcela e etiquetas. É o que separa a próxima que se pode descartar ao desfazer este
     * pagamento da que alguém já ajustou — o valor da conta do mês, por exemplo — e que deve
     * ficar.
     */
    public boolean gerouSemMudancas(DespesaPlanejada sucessora) {
        if (!temProxima()) {
            return false;
        }
        DespesaPlanejada esperada = proxima();
        return sucessora.descricao.equals(esperada.descricao)
            && sucessora.valor.compareTo(esperada.valor) == 0
            && sucessora.prazo.equals(esperada.prazo)
            && sucessora.recorrencia == esperada.recorrencia
            && Objects.equals(sucessora.parcelamento, esperada.parcelamento)
            && sucessora.etiquetas.equals(esperada.etiquetas);
    }

    public boolean estaPaga() {
        return transacaoId != null;
    }

    public boolean seRepete() {
        return recorrencia != null;
    }

    /** Se gera a ocorrência seguinte: se repete, e não é a última parcela. */
    public boolean temProxima() {
        return seRepete() && (parcelamento == null || !parcelamento.eUltima());
    }

    public boolean eParcelada() {
        return parcelamento != null;
    }

    private static Integer ancora(Recorrencia recorrencia, LocalDate prazo) {
        return recorrencia == Recorrencia.MENSAL ? prazo.getDayOfMonth() : null;
    }

    /** Uma montagem com tudo o que esta tem: quem a usa muda só o que muda. */
    private Montagem copia() {
        return reconstituida()
            .id(id)
            .descricao(descricao)
            .valor(valor)
            .prazo(prazo)
            .usuarioId(usuarioId)
            .transacaoId(transacaoId)
            .recorrencia(recorrencia)
            .diaDoVencimento(diaDoVencimento)
            .anteriorId(anteriorId)
            .parcelamento(parcelamento)
            .etiquetas(etiquetas);
    }

    public Long getId() {
        return id;
    }

    public String getDescricao() {
        return descricao;
    }

    public BigDecimal getValor() {
        return valor;
    }

    public LocalDate getPrazo() {
        return prazo;
    }

    public Long getUsuarioId() {
        return usuarioId;
    }

    public Long getTransacaoId() {
        return transacaoId;
    }

    public Recorrencia getRecorrencia() {
        return recorrencia;
    }

    public Integer getDiaDoVencimento() {
        return diaDoVencimento;
    }

    public Long getAnteriorId() {
        return anteriorId;
    }

    public Parcelamento getParcelamento() {
        return parcelamento;
    }

    public Integer getParcela() {
        return parcelamento == null ? null : parcelamento.parcela();
    }

    public Integer getTotalDeParcelas() {
        return parcelamento == null ? null : parcelamento.total();
    }

    public Etiquetas getEtiquetas() {
        return etiquetas;
    }

    public List<Long> getEtiquetaIds() {
        return etiquetas.ids();
    }

    /**
     * Os campos de uma despesa, um a um e pelo nome. Doze argumentos em fila deixavam trocar
     * {@code transacaoId} por {@code anteriorId} sem o compilador notar; aqui cada valor diz
     * aonde vai. O que não se informa fica nulo, e as etiquetas, vazias.
     */
    public static final class Montagem {

        private Long id;
        private String descricao;
        private BigDecimal valor;
        private LocalDate prazo;
        private Long usuarioId;
        private Long transacaoId;
        private Recorrencia recorrencia;
        private Integer diaDoVencimento;
        private Long anteriorId;
        private Parcelamento parcelamento;
        private Etiquetas etiquetas;

        private Montagem() {
        }

        public Montagem id(Long id) {
            this.id = id;
            return this;
        }

        public Montagem descricao(String descricao) {
            this.descricao = descricao;
            return this;
        }

        public Montagem valor(BigDecimal valor) {
            this.valor = valor;
            return this;
        }

        public Montagem prazo(LocalDate prazo) {
            this.prazo = prazo;
            return this;
        }

        public Montagem usuarioId(Long usuarioId) {
            this.usuarioId = usuarioId;
            return this;
        }

        public Montagem transacaoId(Long transacaoId) {
            this.transacaoId = transacaoId;
            return this;
        }

        public Montagem recorrencia(Recorrencia recorrencia) {
            this.recorrencia = recorrencia;
            return this;
        }

        public Montagem diaDoVencimento(Integer diaDoVencimento) {
            this.diaDoVencimento = diaDoVencimento;
            return this;
        }

        public Montagem anteriorId(Long anteriorId) {
            this.anteriorId = anteriorId;
            return this;
        }

        public Montagem parcelamento(Parcelamento parcelamento) {
            this.parcelamento = parcelamento;
            return this;
        }

        public Montagem etiquetas(Etiquetas etiquetas) {
            this.etiquetas = etiquetas;
            return this;
        }

        public DespesaPlanejada criar() {
            return new DespesaPlanejada(this);
        }
    }
}
