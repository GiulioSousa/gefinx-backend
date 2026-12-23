package com.gefinx.backend.planejamento.interfaces.web;

import com.gefinx.backend.apoio.ContasDeTeste;
import com.gefinx.backend.usuarios.infraestrutura.JwtService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * O dízimo contra o banco de verdade: a V20, as chaves compostas, a abertura de conta fora da
 * base, as frações e o caminho de volta pela exclusão da transação.
 *
 * <p>Tudo com a data de hoje, e o início no mês de hoje: assim o teste não depende do dia do
 * mês em que roda.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class DizimoTest {

    private static final int OK = 200;
    private static final int CRIADO = 201;
    private static final int SEM_CONTEUDO = 204;
    private static final int NAO_ENCONTRADO = 404;

    private static final String PREFIXO = "dizimo-";

    private final HttpClient clienteHttp = HttpClient.newHttpClient();
    private final LocalDate hoje = LocalDate.now(ZoneId.of("America/Sao_Paulo"));
    private final String mes = YearMonth.from(hoje).toString();

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private ObjectMapper objectMapper;

    @LocalServerPort
    private int porta;

    private String token;
    private long banco;
    private long trabalho;
    private long combustivel;
    private long lazer;
    private long categoriaDoDizimo;

    /**
     * R$ 500 de abertura, que não é renda; R$ 2.000 de trabalho; R$ 300 de combustível, que
     * desconta; R$ 80 de lazer, que não. Base 1.700, dízimo 170.
     */
    @BeforeEach
    void prepararCenario() {
        token = criarUsuarioEObterToken();
        banco = extrairId(enviar("POST", "/api/contas", token, "{\"nome\":\"Banco\",\"saldoInicial\":500}").body());
        trabalho = criarCategoria(token, "Trabalho", "RECEITA");
        combustivel = criarCategoria(token, "Combustível", "DESPESA");
        lazer = criarCategoria(token, "Lazer", "DESPESA");
        categoriaDoDizimo = criarCategoria(token, "Dízimo", "DESPESA");

        lancar("RECEITA", trabalho, "2000.00");
        lancar("DESPESA", combustivel, "300.00");
        lancar("DESPESA", lazer, "80.00");
    }

    @AfterEach
    void limparDadosDoTeste() {
        jdbcTemplate.update("DELETE FROM usuarios WHERE usuario LIKE ?", PREFIXO + "%");
    }

    @Test
    void semAtivacaoNaoHaDizimo() {
        assertThat(obter("/api/planejamento/dizimo").get("inicio").isNull()).isTrue();
        assertThat(obter("/api/planejamento").get("dizimos")).isEmpty();
    }

    @Test
    void ativadoOMesEntraNoPlanoComAContaInteira() {
        JsonNode configuracao = ativar();

        assertThat(configuracao.get("inicio").asString()).isEqualTo(mes);
        assertThat(configuracao.get("categorias")).hasSize(3);
        for (JsonNode categoria : configuracao.get("categorias")) {
            assertThat(categoria.get("deduzida").asBoolean()).isEqualTo(categoria.get("id").asLong() == combustivel);
        }

        JsonNode plano = obter("/api/planejamento");
        JsonNode dizimo = plano.get("dizimos").get(0);
        assertThat(dizimo.get("mes").asString()).isEqualTo(mes);
        assertThat(dizimo.get("prazo").asString()).isEqualTo(YearMonth.from(hoje).atEndOfMonth().toString());
        assertThat(dizimo.get("receitas").decimalValue()).isEqualByComparingTo("2000.00");
        assertThat(dizimo.get("deducoes").decimalValue()).isEqualByComparingTo("300.00");
        assertThat(dizimo.get("devido").decimalValue()).isEqualByComparingTo("170.00");
        assertThat(dizimo.get("restante").decimalValue()).isEqualByComparingTo("170.00");

        JsonNode item = itemDoDizimo(plano);
        assertThat(item).isNotNull();
        assertThat(item.get("id").isNull()).isTrue();
        assertThat(item.get("valor").decimalValue()).isEqualByComparingTo("170.00");
    }

    @Test
    void pagoEmFracoesESaiDosItensQuandoQuitado() {
        ativar();

        long primeira = pagar("100.00");
        JsonNode dizimo = obter("/api/planejamento").get("dizimos").get(0);
        assertThat(dizimo.get("pago").decimalValue()).isEqualByComparingTo("100.00");
        assertThat(dizimo.get("restante").decimalValue()).isEqualByComparingTo("70.00");
        assertThat(dizimo.get("pagamentos").get(0).get("transacaoId").asLong()).isEqualTo(primeira);
        assertThat(dizimo.get("pagamentos").get(0).get("categoria").asString()).isEqualTo("Dízimo");

        // A segunda passa do restante: a sobra fica como oferta.
        pagar("100.00");
        JsonNode plano = obter("/api/planejamento");
        assertThat(plano.get("dizimos").get(0).get("pago").decimalValue()).isEqualByComparingTo("200.00");
        assertThat(plano.get("dizimos").get(0).get("restante").decimalValue()).isEqualByComparingTo("0");
        assertThat(itemDoDizimo(plano)).isNull();
    }

    @Test
    void aFracaoNaoDescontaMesmoComACategoriaEntreAsDeduzidas() {
        enviar("PUT", "/api/planejamento/dizimo", token,
            "{\"inicio\":\"" + mes + "\",\"categoriasDeduzidas\":[" + combustivel + "," + categoriaDoDizimo + "]}");

        pagar("50.00");

        JsonNode dizimo = obter("/api/planejamento").get("dizimos").get(0);
        assertThat(dizimo.get("deducoes").decimalValue()).isEqualByComparingTo("300.00");
        assertThat(dizimo.get("restante").decimalValue()).isEqualByComparingTo("120.00");
    }

    @Test
    void desfazerPelaRotaOuExcluirATransacaoDevolveORestante() {
        ativar();
        long primeira = pagar("100.00");
        long segunda = pagar("30.00");

        assertThat(enviar("DELETE", "/api/planejamento/dizimo/pagamentos/" + primeira, token, null).statusCode())
            .isEqualTo(SEM_CONTEUDO);
        assertThat(jdbcTemplate.queryForObject(
            "SELECT count(*) FROM transacoes WHERE id = ?", Long.class, primeira)).isZero();
        assertThat(restante()).isEqualByComparingTo("140.00");

        assertThat(enviar("DELETE", "/api/transacoes/" + segunda, token, null).statusCode()).isEqualTo(SEM_CONTEUDO);
        assertThat(restante()).isEqualByComparingTo("170.00");
        assertThat(jdbcTemplate.queryForObject(
            "SELECT count(*) FROM pagamentos_do_dizimo WHERE transacao_id IN (?, ?)", Long.class, primeira, segunda))
            .isZero();
    }

    @Test
    void desfazerNaoAlcancaOutraTransacaoNemOutroUsuario() {
        ativar();
        long fracao = pagar("10.00");
        long gasto = extrairId(lancar("DESPESA", lazer, "5.00"));

        assertThat(enviar("DELETE", "/api/planejamento/dizimo/pagamentos/" + gasto, token, null).statusCode())
            .isEqualTo(NAO_ENCONTRADO);

        String outro = criarUsuarioEObterToken();
        assertThat(enviar("DELETE", "/api/planejamento/dizimo/pagamentos/" + fracao, outro, null).statusCode())
            .isEqualTo(NAO_ENCONTRADO);
        assertThat(restante()).isEqualByComparingTo("160.00");
    }

    @Test
    void recusaCategoriaAlheiaOuDeReceitaEMesFuturo() {
        String outro = criarUsuarioEObterToken();
        long alheia = criarCategoria(outro, "Alheia", "DESPESA");

        assertThat(enviar("PUT", "/api/planejamento/dizimo", token,
            "{\"inicio\":\"" + mes + "\",\"categoriasDeduzidas\":[" + alheia + "]}").statusCode())
            .isEqualTo(NAO_ENCONTRADO);
        assertThat(enviar("PUT", "/api/planejamento/dizimo", token,
            "{\"inicio\":\"" + mes + "\",\"categoriasDeduzidas\":[" + trabalho + "]}").statusCode())
            .isEqualTo(NAO_ENCONTRADO);

        ativar();
        String futuro = YearMonth.from(hoje).plusMonths(1).toString();
        assertThat(enviar("POST", "/api/planejamento/dizimo/" + futuro + "/pagamentos", token, corpoDoPagamento("10.00"))
            .statusCode()).isEqualTo(NAO_ENCONTRADO);
    }

    @Test
    void oRestanteDoMesPassadoSomaAoDeHoje() {
        String passado = YearMonth.from(hoje).minusMonths(1).toString();
        lancarEm("RECEITA", trabalho, "1000.00", YearMonth.from(hoje).minusMonths(1).atDay(1));
        enviar("PUT", "/api/planejamento/dizimo", token,
            "{\"inicio\":\"" + passado + "\",\"categoriasDeduzidas\":[" + combustivel + "]}");

        JsonNode plano = obter("/api/planejamento");
        assertThat(plano.get("dizimos")).hasSize(1);
        JsonNode dizimo = plano.get("dizimos").get(0);
        assertThat(dizimo.get("mes").asString()).isEqualTo(mes);
        assertThat(dizimo.get("anterior").decimalValue()).isEqualByComparingTo("100.00");
        assertThat(dizimo.get("devido").decimalValue()).isEqualByComparingTo("170.00");
        assertThat(dizimo.get("restante").decimalValue()).isEqualByComparingTo("270.00");

        JsonNode item = itemDoDizimo(plano);
        assertThat(item.get("valor").decimalValue()).isEqualByComparingTo("270.00");
        assertThat(item.get("prazo").asString()).isEqualTo(YearMonth.from(hoje).atEndOfMonth().toString());
        for (JsonNode outro : plano.get("itens")) {
            assertThat(outro.get("dizimo").isNull() || mes.equals(outro.get("dizimo").asString())).isTrue();
        }

        pagar("270.00");
        assertThat(restante()).isEqualByComparingTo("0");
    }

    /** O mês passado leva os 100 que não pagou; o de hoje deve 170 + 100, e os 300 pagos passam 30. */
    @Test
    void oHistoricoContaCadaMesDesdeOInicio() {
        assertThat(obter("/api/planejamento/dizimo/historico")).isEmpty();

        String passado = YearMonth.from(hoje).minusMonths(1).toString();
        lancarEm("RECEITA", trabalho, "1000.00", YearMonth.from(hoje).minusMonths(1).atDay(1));
        enviar("PUT", "/api/planejamento/dizimo", token,
            "{\"inicio\":\"" + passado + "\",\"categoriasDeduzidas\":[" + combustivel + "]}");
        pagar("300.00");

        JsonNode historico = obter("/api/planejamento/dizimo/historico");
        assertThat(historico).hasSize(2);
        assertThat(historico.get(0).get("mes").asString()).isEqualTo(passado);
        assertThat(historico.get(0).get("devido").decimalValue()).isEqualByComparingTo("100.00");
        assertThat(historico.get(0).get("levado").decimalValue()).isEqualByComparingTo("100.00");
        assertThat(historico.get(0).get("restante").decimalValue()).isEqualByComparingTo("0");
        assertThat(historico.get(1).get("mes").asString()).isEqualTo(mes);
        assertThat(historico.get(1).get("anterior").decimalValue()).isEqualByComparingTo("100.00");
        assertThat(historico.get(1).get("pago").decimalValue()).isEqualByComparingTo("300.00");
        assertThat(historico.get(1).get("oferta").decimalValue()).isEqualByComparingTo("30.00");
        assertThat(historico.get(1).get("levado").decimalValue()).isEqualByComparingTo("0");
    }

    @Test
    void desativarTiraODizimoDoPlano() {
        ativar();
        pagar("20.00");

        HttpResponse<String> resposta = enviar("PUT", "/api/planejamento/dizimo", token,
            "{\"inicio\":null,\"categoriasDeduzidas\":[" + combustivel + "]}");
        assertThat(resposta.statusCode()).as(resposta.body()).isEqualTo(OK);

        assertThat(obter("/api/planejamento").get("dizimos")).isEmpty();
        assertThat(itemDoDizimo(obter("/api/planejamento"))).isNull();
        assertThat(ativar().get("inicio").asString()).isEqualTo(mes);
        assertThat(restante()).isEqualByComparingTo("150.00");
    }

    private JsonNode ativar() {
        HttpResponse<String> resposta = enviar("PUT", "/api/planejamento/dizimo", token,
            "{\"inicio\":\"" + mes + "\",\"categoriasDeduzidas\":[" + combustivel + "]}");
        assertThat(resposta.statusCode()).as(resposta.body()).isEqualTo(OK);
        return objectMapper.readTree(resposta.body());
    }

    private long pagar(String valor) {
        HttpResponse<String> resposta = enviar("POST", "/api/planejamento/dizimo/" + mes + "/pagamentos", token,
            corpoDoPagamento(valor));
        assertThat(resposta.statusCode()).as(resposta.body()).isEqualTo(CRIADO);
        return objectMapper.readTree(resposta.body()).get("transacaoId").asLong();
    }

    private String corpoDoPagamento(String valor) {
        return "{\"descricao\":\"Dízimo\",\"valor\":" + valor + ",\"dataTransacao\":\"" + hoje
            + "\",\"categoriaId\":" + categoriaDoDizimo + ",\"contaId\":" + banco + "}";
    }

    private java.math.BigDecimal restante() {
        return obter("/api/planejamento").get("dizimos").get(0).get("restante").decimalValue();
    }

    private JsonNode itemDoDizimo(JsonNode plano) {
        for (JsonNode item : plano.get("itens")) {
            if (!item.get("dizimo").isNull() && mes.equals(item.get("dizimo").asString())) {
                return item;
            }
        }
        return null;
    }

    private String lancar(String tipo, long categoriaId, String valor) {
        return lancarEm(tipo, categoriaId, valor, hoje);
    }

    private String lancarEm(String tipo, long categoriaId, String valor, LocalDate data) {
        HttpResponse<String> resposta = enviar("POST", "/api/transacoes", token,
            "{\"descricao\":\"Lançamento\",\"valor\":" + valor + ",\"tipo\":\"" + tipo + "\",\"categoriaId\":"
                + categoriaId + ",\"contaId\":" + banco + ",\"dataTransacao\":\"" + data + "\"}");
        assertThat(resposta.statusCode()).as(resposta.body()).isEqualTo(CRIADO);
        return resposta.body();
    }

    private long criarCategoria(String tokenUsado, String nome, String tipo) {
        HttpResponse<String> resposta = enviar("POST", "/api/categorias", tokenUsado,
            "{\"nome\":\"" + nome + "\",\"tipo\":\"" + tipo + "\"}");
        assertThat(resposta.statusCode()).as(resposta.body()).isEqualTo(CRIADO);
        return extrairId(resposta.body());
    }

    private JsonNode obter(String caminho) {
        HttpResponse<String> resposta = enviar("GET", caminho, token, null);
        assertThat(resposta.statusCode()).as(resposta.body()).isEqualTo(OK);
        return objectMapper.readTree(resposta.body());
    }

    private long extrairId(String corpo) {
        return objectMapper.readTree(corpo).get("id").asLong();
    }

    private String criarUsuarioEObterToken() {
        return jwtService.gerarToken(ContasDeTeste.criar(jdbcTemplate, PREFIXO + System.nanoTime()));
    }

    private HttpResponse<String> enviar(String metodo, String caminho, String tokenUsado, String corpo) {
        HttpRequest.BodyPublisher publisher = corpo == null
            ? HttpRequest.BodyPublishers.noBody()
            : HttpRequest.BodyPublishers.ofString(corpo);

        HttpRequest.Builder builder = HttpRequest.newBuilder()
            .uri(URI.create("http://localhost:" + porta + caminho))
            .header("Content-Type", "application/json")
            .method(metodo, publisher);

        if (tokenUsado != null) {
            builder.header("Authorization", "Bearer " + tokenUsado);
        }

        try {
            return clienteHttp.send(builder.build(), HttpResponse.BodyHandlers.ofString());
        } catch (InterruptedException excecao) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Requisição interrompida", excecao);
        } catch (java.io.IOException excecao) {
            throw new IllegalStateException("Falha ao chamar " + caminho, excecao);
        }
    }
}
