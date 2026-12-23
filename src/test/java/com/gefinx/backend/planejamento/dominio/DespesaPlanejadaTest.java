package com.gefinx.backend.planejamento.dominio;

import com.gefinx.backend.planejamento.dominio.excecoes.EtiquetaRecusadaException;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DespesaPlanejadaTest {

    private static final Long USUARIO = 1L;
    private static final BigDecimal VALOR = new BigDecimal("150.00");

    /** O valor e o dono que quase todo cenário daqui usa; cada teste diz o resto. */
    private static DespesaPlanejada.Montagem umaDespesa() {
        return DespesaPlanejada.reconstituida().valor(VALOR).usuarioId(USUARIO);
    }

    private static DespesaPlanejada nova(String descricao, LocalDate prazo, Recorrencia recorrencia) {
        return DespesaPlanejada.nova(descricao, VALOR, prazo, USUARIO, recorrencia, null, Etiquetas.NENHUMA);
    }

    @Test
    void oDiaDoPrazoViraAAncoraDoMensal() {
        DespesaPlanejada mensal = nova("Luz", LocalDate.of(2027, 1, 31), Recorrencia.MENSAL);
        DespesaPlanejada semanal = nova("Carro", LocalDate.of(2027, 1, 31), Recorrencia.SEMANAL);

        assertThat(mensal.getDiaDoVencimento()).isEqualTo(31);
        assertThat(semanal.getDiaDoVencimento()).isNull();
    }

    @Test
    void aProximaHerdaTudoMenosOPagamentoEApontaParaAAnterior() {
        DespesaPlanejada atual = umaDespesa()
            .id(7L).descricao("Luz").prazo(LocalDate.of(2027, 2, 28)).transacaoId(99L)
            .recorrencia(Recorrencia.MENSAL).diaDoVencimento(31).anteriorId(6L)
            .criar();

        DespesaPlanejada proxima = atual.proxima();

        assertThat(proxima.getId()).isNull();
        assertThat(proxima.getPrazo()).isEqualTo(LocalDate.of(2027, 3, 31));
        assertThat(proxima.getValor()).isEqualByComparingTo(VALOR);
        assertThat(proxima.getRecorrencia()).isEqualTo(Recorrencia.MENSAL);
        assertThat(proxima.getDiaDoVencimento()).isEqualTo(31);
        assertThat(proxima.getAnteriorId()).isEqualTo(7L);
        assertThat(proxima.estaPaga()).isFalse();
    }

    @Test
    void despesaQueNaoSeRepeteNaoTemProxima() {
        DespesaPlanejada avulsa = nova("IPVA", LocalDate.of(2027, 1, 31), null);

        assertThatThrownBy(avulsa::proxima).isInstanceOf(IllegalStateException.class);
    }

    /** Editar o valor da ocorrência de fevereiro não pode trocar o 31 da série pelo 28. */
    @Test
    void editarSemMudarOPrazoMantemAAncora() {
        DespesaPlanejada fevereiro = umaDespesa()
            .id(7L).descricao("Luz").prazo(LocalDate.of(2027, 2, 28))
            .recorrencia(Recorrencia.MENSAL).diaDoVencimento(31).anteriorId(6L)
            .criar();

        DespesaPlanejada soOValor = fevereiro.editada(
            "Luz", new BigDecimal("180.00"), LocalDate.of(2027, 2, 28), Recorrencia.MENSAL, null, Etiquetas.NENHUMA
        );
        DespesaPlanejada outroDia = fevereiro.editada(
            "Luz", VALOR, LocalDate.of(2027, 2, 10), Recorrencia.MENSAL, null, Etiquetas.NENHUMA
        );

        assertThat(soOValor.getDiaDoVencimento()).isEqualTo(31);
        assertThat(soOValor.getAnteriorId()).isEqualTo(6L);
        assertThat(outroDia.getDiaDoVencimento()).isEqualTo(10);
    }

    @Test
    void reconheceAProximaComoNasceuEAEditada() {
        DespesaPlanejada atual = umaDespesa()
            .id(7L).descricao("Luz").prazo(LocalDate.of(2027, 1, 31)).transacaoId(99L)
            .recorrencia(Recorrencia.MENSAL).diaDoVencimento(31)
            .criar();
        DespesaPlanejada comoNasceu = atual.proxima();
        LocalDate prazo = comoNasceu.getPrazo();

        assertThat(atual.gerouSemMudancas(comoNasceu)).isTrue();
        assertThat(atual.gerouSemMudancas(
            comoNasceu.editada("Luz", new BigDecimal("150"), prazo, Recorrencia.MENSAL, null, Etiquetas.NENHUMA)
        )).as("o mesmo valor com outra escala não é edição").isTrue();
        assertThat(atual.gerouSemMudancas(
            comoNasceu.editada("Luz", new BigDecimal("180.00"), prazo, Recorrencia.MENSAL, null, Etiquetas.NENHUMA)
        )).isFalse();
        assertThat(atual.gerouSemMudancas(
            comoNasceu.editada("Luz", VALOR, prazo, null, null, Etiquetas.NENHUMA)
        )).as("a série foi encerrada nela").isFalse();
    }

    @Test
    void tirarARecorrenciaTiraAAncora() {
        DespesaPlanejada mensal = nova("Luz", LocalDate.of(2027, 1, 31), Recorrencia.MENSAL);

        DespesaPlanejada avulsa = mensal.editada("Luz", VALOR, LocalDate.of(2027, 1, 31), null, null, Etiquetas.NENHUMA);

        assertThat(avulsa.seRepete()).isFalse();
        assertThat(avulsa.getDiaDoVencimento()).isNull();
    }

    /** O aluguel semanal passou de quinta para sexta: as outras andam o mesmo dia. */
    @Test
    void naSemanalOPrazoMudadoDeslocaAsOutrasPelosMesmosDias() {
        DespesaPlanejada antes = umaDespesa()
            .id(7L).descricao("Carro").prazo(LocalDate.of(2026, 10, 15)).recorrencia(Recorrencia.SEMANAL).anteriorId(6L)
            .criar();
        DespesaPlanejada depois = antes.editada(
            "Carro novo", new BigDecimal("650.00"), LocalDate.of(2026, 10, 16), Recorrencia.SEMANAL, null, Etiquetas.NENHUMA
        );
        DespesaPlanejada outra = umaDespesa()
            .id(8L).descricao("Carro").prazo(LocalDate.of(2026, 10, 22)).recorrencia(Recorrencia.SEMANAL).anteriorId(7L)
            .criar();

        DespesaPlanejada ajustada = outra.editadaComo(antes, depois);

        assertThat(ajustada.getId()).isEqualTo(8L);
        assertThat(ajustada.getAnteriorId()).isEqualTo(7L);
        assertThat(ajustada.getDescricao()).isEqualTo("Carro novo");
        assertThat(ajustada.getValor()).isEqualByComparingTo("650.00");
        assertThat(ajustada.getPrazo()).isEqualTo(LocalDate.of(2026, 10, 23));
    }

    /** O vencimento mensal passou para o dia 31: novembro cai no 30, e a âncora é o 31. */
    @Test
    void naMensalOPrazoMudadoLevaAsOutrasAoNovoDia() {
        DespesaPlanejada antes = luzDoDia10(7L, LocalDate.of(2026, 10, 10), null);
        DespesaPlanejada depois = antes.editada("Luz", VALOR, LocalDate.of(2026, 10, 31), Recorrencia.MENSAL, null, Etiquetas.NENHUMA);
        DespesaPlanejada novembro = luzDoDia10(8L, LocalDate.of(2026, 11, 10), 7L);

        DespesaPlanejada ajustada = novembro.editadaComo(antes, depois);

        assertThat(ajustada.getPrazo()).isEqualTo(LocalDate.of(2026, 11, 30));
        assertThat(ajustada.getDiaDoVencimento()).isEqualTo(31);
    }

    @Test
    void semMudarOPrazoAsOutrasFicamNoDelas() {
        DespesaPlanejada antes = luzDoDia10(7L, LocalDate.of(2026, 10, 10), null);
        DespesaPlanejada depois = antes.editada(
            "Luz", new BigDecimal("180.00"), LocalDate.of(2026, 10, 10), Recorrencia.MENSAL, null, Etiquetas.NENHUMA
        );
        DespesaPlanejada novembro = luzDoDia10(8L, LocalDate.of(2026, 11, 10), 7L);

        DespesaPlanejada ajustada = novembro.editadaComo(antes, depois);

        assertThat(ajustada.getPrazo()).isEqualTo(LocalDate.of(2026, 11, 10));
        assertThat(ajustada.getValor()).isEqualByComparingTo("180.00");
    }

    private static DespesaPlanejada luzDoDia10(Long id, LocalDate prazo, Long anteriorId) {
        return umaDespesa()
            .id(id).descricao("Luz").prazo(prazo).recorrencia(Recorrencia.MENSAL).diaDoVencimento(10).anteriorId(anteriorId)
            .criar();
    }

    private static DespesaPlanejada parcelada(int parcela, int total) {
        return umaDespesa()
            .id(7L).descricao("Notebook").prazo(LocalDate.of(2026, 11, 10))
            .recorrencia(Recorrencia.MENSAL).diaDoVencimento(10).anteriorId(6L)
            .parcelamento(new Parcelamento(parcela, total))
            .criar();
    }

    @Test
    void aProximaParcelaLevaONumeroSeguinte() {
        DespesaPlanejada proxima = parcelada(2, 6).proxima();

        assertThat(proxima.getParcela()).isEqualTo(3);
        assertThat(proxima.getTotalDeParcelas()).isEqualTo(6);
        assertThat(proxima.getPrazo()).isEqualTo(LocalDate.of(2026, 12, 10));
    }

    /** A última não gera outra, nem quando paga, nem dentro dos 30 dias do plano. */
    @Test
    void aUltimaParcelaNaoTemProxima() {
        DespesaPlanejada ultima = parcelada(6, 6);

        assertThat(ultima.seRepete()).isTrue();
        assertThat(ultima.temProxima()).isFalse();
        assertThat(ultima.temAProximaNoPlanoEm(LocalDate.of(2026, 11, 30))).isFalse();
        assertThatThrownBy(ultima::proxima).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void parcelasPrecisamDosDoisNumerosDaRepeticaoEDeCaberNoTotal() {
        LocalDate prazo = LocalDate.of(2026, 11, 10);

        assertThatThrownBy(() -> Parcelamento.de(2, null))
            .extracting("campo").isEqualTo("totalDeParcelas");
        assertThatThrownBy(() -> Parcelamento.de(7, 6))
            .extracting("campo").isEqualTo("parcela");
        assertThatThrownBy(() -> DespesaPlanejada.nova("Notebook", VALOR, prazo, USUARIO, null, new Parcelamento(2, 6), Etiquetas.NENHUMA))
            .extracting("campo").isEqualTo("recorrencia");
        assertThat(
            DespesaPlanejada.nova("Notebook", VALOR, prazo, USUARIO, Recorrencia.MENSAL, new Parcelamento(6, 6), Etiquetas.NENHUMA)
                .temProxima()
        ).isFalse();
    }

    /** A regra vale também para a que volta do banco, e não só para a que nasce agora. */
    @Test
    void aMontagemRecusaParcelasSemRepeticao() {
        assertThatThrownBy(() -> umaDespesa().descricao("Notebook").parcelamento(new Parcelamento(1, 3)).criar())
            .extracting("campo").isEqualTo("recorrencia");
    }

    @Test
    void aProximaComOutraParcelaNaoEstaComoNasceu() {
        DespesaPlanejada atual = parcelada(2, 6);
        DespesaPlanejada proxima = atual.proxima();

        assertThat(atual.gerouSemMudancas(proxima)).isTrue();
        assertThat(atual.gerouSemMudancas(proxima.comParcelas(4, 6))).isFalse();
    }

    /** Tirar a repetição de toda a série tira as parcelas junto. */
    @Test
    void semRepeticaoAsParcelasSaem() {
        DespesaPlanejada antes = parcelada(2, 6);
        DespesaPlanejada depois = antes.editada("Notebook", VALOR, antes.getPrazo(), null, null, Etiquetas.NENHUMA);

        DespesaPlanejada outra = parcelada(3, 6).editadaComo(antes, depois);

        assertThat(outra.getRecorrencia()).isNull();
        assertThat(outra.getParcela()).isNull();
        assertThat(outra.getTotalDeParcelas()).isNull();
    }

    @Test
    void aAnteriorViraAUltimaParcela() {
        DespesaPlanejada encerrada = parcelada(5, 6).comoUltimaParcela();

        assertThat(encerrada.getParcela()).isEqualTo(5);
        assertThat(encerrada.getTotalDeParcelas()).isEqualTo(5);
        assertThat(encerrada.temProxima()).isFalse();
    }

    /** As etiquetas passam adiante como a descrição, e nenhum dos caminhos que encerram a série as perde. */
    @Test
    void asEtiquetasSeguemNaSerie() {
        DespesaPlanejada atual = DespesaPlanejada.nova(
            "Fone", VALOR, LocalDate.of(2027, 1, 10), USUARIO, Recorrencia.MENSAL, new Parcelamento(1, 3), new Etiquetas(List.of(4L, 7L))
        );

        assertThat(atual.proxima().getEtiquetaIds()).containsExactly(4L, 7L);
        assertThat(atual.semRecorrencia().getEtiquetaIds()).containsExactly(4L, 7L);
        assertThat(atual.comoUltimaParcela().getEtiquetaIds()).containsExactly(4L, 7L);
        assertThat(atual.pagaCom(99L).semPagamento().getEtiquetaIds()).containsExactly(4L, 7L);
    }

    @Test
    void editarSemEtiquetasTiraAsDela() {
        DespesaPlanejada atual = DespesaPlanejada.nova(
            "Fone", VALOR, LocalDate.of(2027, 1, 10), USUARIO, null, null, new Etiquetas(List.of(4L))
        );

        assertThat(atual.editada("Fone novo", VALOR, LocalDate.of(2027, 1, 10), null, null, Etiquetas.NENHUMA).getEtiquetaIds())
            .isEmpty();
        assertThat(atual.editada("Fone novo", VALOR, LocalDate.of(2027, 1, 10), null, null, new Etiquetas(null)).getEtiquetaIds())
            .as("a lista ausente na requisição é nenhuma etiqueta").isEmpty();
    }

    /** Um conjunto: sem repetição, e na mesma ordem venha como vier — a comparação da próxima depende disso. */
    @Test
    void asEtiquetasVemSemRepeticaoEEmOrdem() {
        assertThat(new Etiquetas(List.of(9L, 4L, 9L)).ids()).containsExactly(4L, 9L);
        assertThat(new Etiquetas(List.of(9L, 4L))).isEqualTo(new Etiquetas(List.of(4L, 9L)));
    }

    @Test
    void ateTresEtiquetasPorDespesa() {
        assertThat(new Etiquetas(List.of(1L, 2L, 3L, 3L)).ids()).hasSize(3);
        assertThatThrownBy(() -> new Etiquetas(List.of(1L, 2L, 3L, 4L)))
            .isInstanceOf(EtiquetaRecusadaException.class)
            .hasMessage("Escolha no máximo 3 etiquetas por despesa");
    }

    /** Trocar as etiquetas da próxima é editá-la: desfazer o pagamento da anterior não a descarta. */
    @Test
    void aProximaComOutrasEtiquetasNaoEstaComoNasceu() {
        DespesaPlanejada atual = DespesaPlanejada.nova(
            "Fone", VALOR, LocalDate.of(2027, 1, 10), USUARIO, Recorrencia.MENSAL, null, new Etiquetas(List.of(4L))
        );
        DespesaPlanejada proxima = atual.proxima();

        assertThat(atual.gerouSemMudancas(proxima)).isTrue();
        assertThat(atual.gerouSemMudancas(
            proxima.editada("Fone", VALOR, proxima.getPrazo(), Recorrencia.MENSAL, null, new Etiquetas(List.of(4L, 5L)))
        )).isFalse();
    }
}
