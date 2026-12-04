package com.gefinx.backend.usuarios.interfaces.web;

import com.gefinx.backend.apoio.ContasDeTeste;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * O token de renovação de ponta a ponta, com Tomcat de verdade: o cookie, a rotação, a detecção
 * de cópia e a convivência com a marca de revogação. O relógio não é injetado; para simular o
 * tempo passando, o teste mexe nos instantes gravados no banco.
 */
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    // Os limites por origem não são o objeto deste teste, e o balde é dividido pela classe toda.
    properties = {
        "gefinx.limite-requisicoes.login.tentativas=100",
        "gefinx.limite-requisicoes.renovacao.tentativas=1000"
    }
)
class RenovacaoDeSessaoTest {

    private static final int OK = 200;
    private static final int SEM_CONTEUDO = 204;
    private static final int NAO_AUTORIZADO = 401;
    private static final int CONFLITO = 409;

    private static final String PREFIXO = "renovacao-";
    private static final Pattern COOKIE = Pattern.compile("^gefinx_renovacao=([^;]*)");
    private static final Pattern MAX_AGE = Pattern.compile("Max-Age=(\\d+)");

    private final HttpClient clienteHttp = HttpClient.newHttpClient();

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @LocalServerPort
    private int porta;

    /** O CASCADE de {@code usuarios} leva os tokens junto. */
    @AfterEach
    void removerContasDoTeste() {
        jdbcTemplate.update("DELETE FROM usuarios WHERE usuario LIKE ?", PREFIXO + "%");
    }

    @Test
    void oLoginEntregaOTokenNumCookieQueOJavaScriptNaoLe() {
        var resposta = entrar(criarConta());

        String cabecalho = cabecalhoDoCookie(resposta);
        assertThat(cabecalho)
            .contains("HttpOnly")
            .contains("Secure")
            .contains("SameSite=Strict")
            .contains("Path=/api/auth");
        assertThat(maxAge(cabecalho))
            .as("30 dias de inatividade")
            .isBetween(30L * 24 * 3600 - 60, 30L * 24 * 3600);
        assertThat(resposta.body()).doesNotContain(valorDoCookie(resposta));
    }

    @Test
    void oBancoGuardaSoOHash() {
        String usuario = criarConta();
        String token = valorDoCookie(entrar(usuario));

        List<String> hashes = jdbcTemplate.queryForList(
            "SELECT t.hash FROM tokens_de_renovacao t JOIN usuarios u ON u.id = t.usuario_id WHERE u.usuario = ?",
            String.class, usuario
        );
        assertThat(hashes).hasSize(1);
        assertThat(hashes.get(0)).hasSize(64).isNotEqualTo(token);
    }

    @Test
    void renovarTrocaOTokenEDevolveUmJwtQueFunciona() {
        String token = valorDoCookie(entrar(criarConta()));

        var renovada = renovar(token);

        assertThat(renovada.statusCode()).isEqualTo(OK);
        String novo = valorDoCookie(renovada);
        assertThat(novo).isNotBlank().isNotEqualTo(token);
        assertThat(consultarSaldo(extrairJwt(renovada.body()))).isEqualTo(OK);
        assertThat(renovada.body()).contains("\"usuario\":\"" + PREFIXO);
        assertThat(renovar(novo).statusCode()).as("o novo também renova").isEqualTo(OK);
    }

    @Test
    void semCookieNaoHaSessao() {
        var resposta = enviar("POST", "/api/auth/renovar", null, null, null);

        assertThat(resposta.statusCode()).isEqualTo(NAO_AUTORIZADO);
        assertThat(maxAge(cabecalhoDoCookie(resposta))).as("o cookie é apagado").isZero();
    }

    @Test
    void tokenDesconhecidoEhRecusado() {
        assertThat(renovar("um-token-que-nunca-existiu").statusCode()).isEqualTo(NAO_AUTORIZADO);
    }

    /**
     * Duas abas renovando juntas: a segunda chega com o token que a primeira acabou de trocar.
     * Recebe 409, sem token, e a sessão continua viva para quem tem o token novo.
     */
    @Test
    void oTokenRecemTrocadoPedeParaTentarDeNovoSemDerrubarASessao() {
        String token = valorDoCookie(entrar(criarConta()));
        String novo = valorDoCookie(renovar(token));

        var segundaAba = renovar(token);

        assertThat(segundaAba.statusCode()).isEqualTo(CONFLITO);
        assertThat(segundaAba.headers().allValues("set-cookie")).isEmpty();
        assertThat(renovar(novo).statusCode()).isEqualTo(OK);
    }

    /** Um token trocado há mais tempo que a tolerância voltou: foi copiado. A sessão inteira cai. */
    @Test
    void oTokenCopiadoDerrubaASessaoInteira() {
        String usuario = criarConta();
        String token = valorDoCookie(entrar(usuario));
        String novo = valorDoCookie(renovar(token));
        recuarTrocas(usuario, "1 minute");

        assertThat(renovar(token).statusCode()).isEqualTo(NAO_AUTORIZADO);
        assertThat(renovar(novo).statusCode())
            .as("o dono também perde a sessão: não há como saber qual dos dois é o legítimo")
            .isEqualTo(NAO_AUTORIZADO);
    }

    @Test
    void aCopiaDerrubaSoASessaoDeOndeVeio() {
        String usuario = criarConta();
        String noCelular = valorDoCookie(entrar(usuario));
        String noComputador = valorDoCookie(entrar(usuario));
        renovar(noCelular);
        recuarTrocas(usuario, "1 minute");

        renovar(noCelular);

        assertThat(renovar(noComputador).statusCode()).isEqualTo(OK);
    }

    @Test
    void tokenVencidoEhRecusado() {
        String usuario = criarConta();
        String token = valorDoCookie(entrar(usuario));
        jdbcTemplate.update("""
            UPDATE tokens_de_renovacao SET emitido_em = emitido_em - INTERVAL '31 days',
                   sessao_iniciada_em = sessao_iniciada_em - INTERVAL '31 days',
                   expira_em = expira_em - INTERVAL '31 days'
            WHERE usuario_id = (SELECT id FROM usuarios WHERE usuario = ?)
            """, usuario);

        assertThat(renovar(token).statusCode()).isEqualTo(NAO_AUTORIZADO);
    }

    /** Usada todo dia, a sessão ainda acaba 90 dias depois do login. */
    @Test
    void pertoDoTetoOCookieDuraSoOQueFaltaParaEle() {
        String usuario = criarConta();
        String token = valorDoCookie(entrar(usuario));
        jdbcTemplate.update("""
            UPDATE tokens_de_renovacao SET sessao_iniciada_em = sessao_iniciada_em - INTERVAL '89 days'
            WHERE usuario_id = (SELECT id FROM usuarios WHERE usuario = ?)
            """, usuario);

        var renovada = renovar(token);

        assertThat(renovada.statusCode()).isEqualTo(OK);
        assertThat(maxAge(cabecalhoDoCookie(renovada))).isBetween(23L * 3600, 24L * 3600);
    }

    @Test
    void sairEncerraASessaoEApagaOCookie() {
        String token = valorDoCookie(entrar(criarConta()));

        var saida = enviar("POST", "/api/auth/sair", null, token, null);

        assertThat(saida.statusCode()).isEqualTo(SEM_CONTEUDO);
        assertThat(maxAge(cabecalhoDoCookie(saida))).isZero();
        assertThat(renovar(token).statusCode()).isEqualTo(NAO_AUTORIZADO);
    }

    @Test
    void sairSemCookieNaoEhErro() {
        assertThat(enviar("POST", "/api/auth/sair", null, null, null).statusCode()).isEqualTo(SEM_CONTEUDO);
    }

    @Test
    void encerrarTodasAsSessoesDerrubaOsTokensDeRenovacao() {
        String usuario = criarConta();
        var login = entrar(usuario);
        String outroAparelho = valorDoCookie(entrar(usuario));

        var resposta = enviar("DELETE", "/api/sessoes", extrairJwt(login.body()), null, null);

        assertThat(resposta.statusCode()).isEqualTo(SEM_CONTEUDO);
        assertThat(maxAge(cabecalhoDoCookie(resposta))).isZero();
        assertThat(renovar(valorDoCookie(login)).statusCode()).isEqualTo(NAO_AUTORIZADO);
        assertThat(renovar(outroAparelho).statusCode()).isEqualTo(NAO_AUTORIZADO);
    }

    /**
     * A marca de revogação vale para o token de renovação mesmo sem a exclusão: é a regra, e a
     * exclusão é só limpeza. Aqui a marca é gravada direto no banco, sem passar pelo serviço.
     */
    @Test
    void aMarcaDeRevogacaoRecusaTokenEmitidoAntesDela() {
        String usuario = criarConta();
        String token = valorDoCookie(entrar(usuario));
        jdbcTemplate.update(
            "UPDATE usuarios SET sessoes_validas_apos = now() + INTERVAL '1 second' WHERE usuario = ?", usuario
        );

        assertThat(renovar(token).statusCode()).isEqualTo(NAO_AUTORIZADO);
    }

    @Test
    void trocarASenhaDerrubaOsOutrosAparelhosEEntregaUmCookieNovo() {
        String usuario = criarConta();
        var login = entrar(usuario);
        String outroAparelho = valorDoCookie(entrar(usuario));

        var troca = enviar("PUT", "/api/conta/senha", extrairJwt(login.body()), null,
            "{\"senhaAtual\":\"" + ContasDeTeste.SENHA + "\",\"novaSenha\":\"outra frase de senha bem longa\"}");

        assertThat(troca.statusCode()).isEqualTo(OK);
        assertThat(renovar(outroAparelho).statusCode()).isEqualTo(NAO_AUTORIZADO);
        assertThat(renovar(valorDoCookie(login)).statusCode())
            .as("o cookie de antes da troca também")
            .isEqualTo(NAO_AUTORIZADO);
        assertThat(renovar(valorDoCookie(troca)).statusCode()).isEqualTo(OK);
    }

    private String criarConta() {
        String usuario = PREFIXO + System.nanoTime();
        ContasDeTeste.criar(jdbcTemplate, usuario);
        return usuario;
    }

    private HttpResponse<String> entrar(String usuario) {
        var resposta = enviar("POST", "/api/auth/login", null, null,
            "{\"usuario\":\"" + usuario + "\",\"senha\":\"" + ContasDeTeste.SENHA + "\"}");
        assertThat(resposta.statusCode()).isEqualTo(OK);
        return resposta;
    }

    private HttpResponse<String> renovar(String token) {
        return enviar("POST", "/api/auth/renovar", null, token, null);
    }

    private int consultarSaldo(String jwt) {
        return enviar("GET", "/api/saldo", jwt, null, null).statusCode();
    }

    /** Põe as trocas de token do usuário no passado, além da tolerância de concorrência. */
    private void recuarTrocas(String usuario, String intervalo) {
        jdbcTemplate.update(
            "UPDATE tokens_de_renovacao SET substituido_em = substituido_em - CAST(? AS INTERVAL) "
                + "WHERE substituido_em IS NOT NULL AND usuario_id = (SELECT id FROM usuarios WHERE usuario = ?)",
            intervalo, usuario
        );
    }

    private static String cabecalhoDoCookie(HttpResponse<String> resposta) {
        return resposta.headers().allValues("set-cookie").stream()
            .filter(valor -> valor.startsWith("gefinx_renovacao="))
            .findFirst()
            .orElseThrow(() -> new AssertionError("sem Set-Cookie do token de renovação"));
    }

    private static String valorDoCookie(HttpResponse<String> resposta) {
        Matcher m = COOKIE.matcher(cabecalhoDoCookie(resposta));
        assertThat(m.find()).isTrue();
        return m.group(1);
    }

    private static long maxAge(String cabecalho) {
        Matcher m = MAX_AGE.matcher(cabecalho);
        assertThat(m.find()).as("Max-Age em " + cabecalho).isTrue();
        return Long.parseLong(m.group(1));
    }

    private static String extrairJwt(String corpo) {
        return corpo.replaceAll(".*\"token\":\"([^\"]+)\".*", "$1");
    }

    private HttpResponse<String> enviar(String metodo, String caminho, String jwt, String cookie, String corpo) {
        HttpRequest.BodyPublisher publisher = corpo == null
            ? HttpRequest.BodyPublishers.noBody()
            : HttpRequest.BodyPublishers.ofString(corpo);

        HttpRequest.Builder builder = HttpRequest.newBuilder()
            .uri(URI.create("http://localhost:" + porta + caminho))
            .header("Content-Type", "application/json")
            .method(metodo, publisher);

        if (jwt != null) {
            builder.header("Authorization", "Bearer " + jwt);
        }
        if (cookie != null) {
            builder.header("Cookie", "gefinx_renovacao=" + cookie);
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
