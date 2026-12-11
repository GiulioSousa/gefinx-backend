package com.gefinx.backend.usuarios.interfaces.web;

import com.gefinx.backend.apoio.ContasDeTeste;
import org.junit.jupiter.api.AfterEach;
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
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Os códigos de recuperação de ponta a ponta, com Tomcat de verdade: gerar dentro da conta, usar
 * na tela de login, e o que isso faz com a senha, as sessões e a trava por conta.
 */
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    // Os limites por origem não são o objeto deste teste, e o balde é dividido pela classe toda.
    // O por conta fica no valor de produção: é ele que o teste da conta travada exercita.
    properties = {
        "gefinx.limite-requisicoes.login.tentativas=1000",
        "gefinx.limite-requisicoes.renovacao.tentativas=1000",
        "gefinx.limite-requisicoes.recuperacao.tentativas=1000"
    }
)
class RecuperacaoDeSenhaTest {

    private static final int OK = 200;
    private static final int REQUISICAO_INVALIDA = 400;
    private static final int NAO_AUTORIZADO = 401;
    private static final int MUITAS_TENTATIVAS = 429;

    private static final String PREFIXO = "recuperacao-";
    private static final String NOVA_SENHA = "outra frase de senha";
    private static final Pattern COOKIE = Pattern.compile("^gefinx_renovacao=([^;]*)");

    private final HttpClient clienteHttp = HttpClient.newHttpClient();

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private ObjectMapper objectMapper;

    @LocalServerPort
    private int porta;

    /** O CASCADE de {@code usuarios} leva os códigos e os tokens junto. */
    @AfterEach
    void removerContasDoTeste() {
        jdbcTemplate.update("DELETE FROM usuarios WHERE usuario LIKE ?", PREFIXO + "%");
    }

    @Test
    void semCodigosASituacaoEhVazia() {
        String jwt = jwt(entrar(criarConta(), ContasDeTeste.SENHA));

        JsonNode situacao = json(enviar("GET", "/api/conta/codigos-de-recuperacao", jwt, null));

        assertThat(situacao.get("total").asInt()).isZero();
        assertThat(situacao.get("restantes").asInt()).isZero();
        assertThat(situacao.get("geradosEm").isNull()).isTrue();
    }

    @Test
    void aSituacaoEGerarExigemSessao() {
        assertThat(enviar("GET", "/api/conta/codigos-de-recuperacao", null, null).statusCode()).isEqualTo(NAO_AUTORIZADO);
        assertThat(enviar("POST", "/api/conta/codigos-de-recuperacao", null, senha(ContasDeTeste.SENHA)).statusCode())
            .isEqualTo(NAO_AUTORIZADO);
    }

    @Test
    void gerarComASenhaErradaEhRecusadoNoCampoDelaSemGerar() {
        String jwt = jwt(entrar(criarConta(), ContasDeTeste.SENHA));

        var resposta = enviar("POST", "/api/conta/codigos-de-recuperacao", jwt, senha("nao e a senha"));

        assertThat(resposta.statusCode()).isEqualTo(REQUISICAO_INVALIDA);
        assertThat(json(resposta).get("erros").get("senha").asString()).isEqualTo("A senha não confere");
        assertThat(json(enviar("GET", "/api/conta/codigos-de-recuperacao", jwt, null)).get("total").asInt()).isZero();
    }

    @Test
    void gerarDevolveDezCodigosSemCacheEOBancoGuardaSoOHash() {
        String usuario = criarConta();
        String jwt = jwt(entrar(usuario, ContasDeTeste.SENHA));

        var resposta = enviar("POST", "/api/conta/codigos-de-recuperacao", jwt, senha(ContasDeTeste.SENHA));

        assertThat(resposta.statusCode()).as(resposta.body()).isEqualTo(OK);
        assertThat(resposta.headers().firstValue("cache-control")).hasValueSatisfying(valor -> assertThat(valor).contains("no-store"));
        List<String> codigos = codigosDe(resposta);
        assertThat(codigos).hasSize(10).doesNotHaveDuplicates();

        List<String> hashes = jdbcTemplate.queryForList(
            "SELECT c.hash FROM codigos_de_recuperacao c JOIN usuarios u ON u.id = c.usuario_id WHERE u.usuario = ?",
            String.class, usuario
        );
        assertThat(hashes).hasSize(10).allMatch(hash -> hash.matches("^[0-9a-f]{64}$"));
        assertThat(hashes).doesNotContainAnyElementsOf(codigos);

        JsonNode situacao = json(enviar("GET", "/api/conta/codigos-de-recuperacao", jwt, null));
        assertThat(situacao.get("total").asInt()).isEqualTo(10);
        assertThat(situacao.get("restantes").asInt()).isEqualTo(10);
        assertThat(situacao.get("geradosEm").isNull()).isFalse();
    }

    /**
     * O caminho inteiro: a senha muda, quem recuperou já entra, e quem estava com a sessão antiga,
     * o JWT ou o token de renovação, perde.
     */
    @Test
    void recuperarTrocaASenhaEntraEDerrubaAsOutrasSessoes() {
        String usuario = criarConta();
        var login = entrar(usuario, ContasDeTeste.SENHA);
        String jwtAntigo = jwt(login);
        String cookieAntigo = cookie(login);
        List<String> codigos = gerarCodigos(jwtAntigo);

        var resposta = recuperar(usuario, codigos.get(0), NOVA_SENHA);

        assertThat(resposta.statusCode()).as(resposta.body()).isEqualTo(OK);
        JsonNode corpo = json(resposta);
        assertThat(corpo.get("usuario").asString()).isEqualTo(usuario);
        assertThat(corpo.get("codigosRestantes").asInt()).isEqualTo(9);
        assertThat(cookie(resposta)).isNotBlank();
        assertThat(consultarSaldo(corpo.get("token").asString())).as("já entra").isEqualTo(OK);
        assertThat(renovar(cookie(resposta))).as("o cookie novo renova").isEqualTo(OK);

        assertThat(consultarSaldo(jwtAntigo)).isEqualTo(NAO_AUTORIZADO);
        assertThat(renovar(cookieAntigo)).isEqualTo(NAO_AUTORIZADO);
        assertThat(entrar(usuario, ContasDeTeste.SENHA).statusCode()).isEqualTo(NAO_AUTORIZADO);
        assertThat(entrar(usuario, NOVA_SENHA).statusCode()).isEqualTo(OK);
    }

    @Test
    void cadaCodigoServeUmaVezSo() {
        String usuario = criarConta();
        List<String> codigos = gerarCodigos(jwt(entrar(usuario, ContasDeTeste.SENHA)));

        assertThat(recuperar(usuario, codigos.get(3), NOVA_SENHA).statusCode()).isEqualTo(OK);
        assertThat(recuperar(usuario, codigos.get(3), "uma terceira frase de senha").statusCode()).isEqualTo(NAO_AUTORIZADO);
        assertThat(recuperar(usuario, codigos.get(4), "uma terceira frase de senha").statusCode()).isEqualTo(OK);
    }

    @Test
    void aceitaOCodigoEmMinusculasESemHifens() {
        String usuario = criarConta();
        String codigo = gerarCodigos(jwt(entrar(usuario, ContasDeTeste.SENHA))).get(0);

        var resposta = recuperar(usuario, codigo.replace("-", "").toLowerCase(Locale.ROOT), NOVA_SENHA);

        assertThat(resposta.statusCode()).as(resposta.body()).isEqualTo(OK);
    }

    /**
     * Conta inexistente, código errado, código de outra conta, código já usado e texto que nem
     * tem forma de código: a mesma resposta, para a tela não dizer quais contas existem.
     */
    @Test
    void todasAsRecusasRespondemIgual() {
        String usuario = criarConta();
        String outro = criarConta();
        List<String> meus = gerarCodigos(jwt(entrar(usuario, ContasDeTeste.SENHA)));
        List<String> doOutro = gerarCodigos(jwt(entrar(outro, ContasDeTeste.SENHA)));
        recuperar(usuario, meus.get(0), NOVA_SENHA);

        List<HttpResponse<String>> recusas = List.of(
            recuperar(PREFIXO + "ninguem-" + UUID.randomUUID(), meus.get(1), NOVA_SENHA),
            recuperar(usuario, "2222-2222-2222", NOVA_SENHA),
            recuperar(usuario, doOutro.get(0), NOVA_SENHA),
            recuperar(usuario, meus.get(0), NOVA_SENHA),
            recuperar(usuario, "nao e um codigo", NOVA_SENHA)
        );

        assertThat(recusas).allSatisfy(resposta -> {
            assertThat(resposta.statusCode()).isEqualTo(NAO_AUTORIZADO);
            assertThat(json(resposta).get("mensagem").asString()).isEqualTo("Usuário ou código de recuperação inválidos");
            assertThat(resposta.headers().allValues("set-cookie")).isEmpty();
        });
        assertThat(entrar(outro, ContasDeTeste.SENHA).statusCode()).as("a conta do outro não mudou").isEqualTo(OK);
    }

    @Test
    void gerarDeNovoAnulaOConjuntoAnterior() {
        String usuario = criarConta();
        String jwt = jwt(entrar(usuario, ContasDeTeste.SENHA));
        List<String> antigos = gerarCodigos(jwt);
        List<String> novos = gerarCodigos(jwt);

        assertThat(recuperar(usuario, antigos.get(0), NOVA_SENHA).statusCode()).isEqualTo(NAO_AUTORIZADO);
        assertThat(recuperar(usuario, novos.get(0), NOVA_SENHA).statusCode()).isEqualTo(OK);
    }

    /** A política da senha vale aqui também, e a recusa não gasta o código. */
    @Test
    void senhaNovaFracaEhRecusadaSemQueimarOCodigo() {
        String usuario = criarConta();
        String codigo = gerarCodigos(jwt(entrar(usuario, ContasDeTeste.SENHA))).get(0);

        var fraca = recuperar(usuario, codigo, "curta");

        assertThat(fraca.statusCode()).isEqualTo(REQUISICAO_INVALIDA);
        assertThat(json(fraca).get("erros").has("novaSenha")).isTrue();
        assertThat(recuperar(usuario, codigo, NOVA_SENHA).statusCode()).isEqualTo(OK);
    }

    /** A saída de quem foi travado por terceiro: a recuperação passa pela trava e a zera. */
    @Test
    void recuperarFuncionaComAContaTravadaELiberaOLogin() {
        String usuario = criarConta();
        List<String> codigos = gerarCodigos(jwt(entrar(usuario, ContasDeTeste.SENHA)));
        int status;
        int tentativas = 0;
        do {
            status = entrar(usuario, "senha errada de proposito").statusCode();
            tentativas++;
        } while (status != MUITAS_TENTATIVAS && tentativas < 50);
        assertThat(status).as("a conta precisa estar travada para o teste valer").isEqualTo(MUITAS_TENTATIVAS);

        assertThat(recuperar(usuario, codigos.get(0), NOVA_SENHA).statusCode()).isEqualTo(OK);
        assertThat(entrar(usuario, NOVA_SENHA).statusCode()).isEqualTo(OK);
    }

    /** Se errar contasse na trava por conta, quem quisesse atrapalhar travaria o login por aqui. */
    @Test
    void errarOCodigoNaoTravaOLogin() {
        String usuario = criarConta();
        for (int i = 0; i < 15; i++) {
            assertThat(recuperar(usuario, "2222-2222-2222", NOVA_SENHA).statusCode()).isEqualTo(NAO_AUTORIZADO);
        }

        assertThat(entrar(usuario, ContasDeTeste.SENHA).statusCode()).isEqualTo(OK);
    }

    private String criarConta() {
        String usuario = PREFIXO + UUID.randomUUID().toString().substring(0, 8);
        ContasDeTeste.criar(jdbcTemplate, usuario);
        return usuario;
    }

    private HttpResponse<String> entrar(String usuario, String senha) {
        return enviar("POST", "/api/auth/login", null,
            "{\"usuario\":\"" + usuario + "\",\"senha\":\"" + senha + "\"}");
    }

    private List<String> gerarCodigos(String jwt) {
        var resposta = enviar("POST", "/api/conta/codigos-de-recuperacao", jwt, senha(ContasDeTeste.SENHA));
        assertThat(resposta.statusCode()).as(resposta.body()).isEqualTo(OK);
        return codigosDe(resposta);
    }

    private HttpResponse<String> recuperar(String usuario, String codigo, String novaSenha) {
        return enviar("POST", "/api/auth/recuperar", null,
            "{\"usuario\":\"" + usuario + "\",\"codigo\":\"" + codigo + "\",\"novaSenha\":\"" + novaSenha + "\"}");
    }

    private int renovar(String cookie) {
        HttpRequest requisicao = HttpRequest.newBuilder()
            .uri(URI.create("http://localhost:" + porta + "/api/auth/renovar"))
            .header("Cookie", "gefinx_renovacao=" + cookie)
            .POST(HttpRequest.BodyPublishers.noBody())
            .build();
        return mandar(requisicao).statusCode();
    }

    private int consultarSaldo(String jwt) {
        return enviar("GET", "/api/saldo", jwt, null).statusCode();
    }

    private static String senha(String senha) {
        return "{\"senha\":\"" + senha + "\"}";
    }

    private List<String> codigosDe(HttpResponse<String> resposta) {
        List<String> codigos = new ArrayList<>();
        json(resposta).get("codigos").forEach(no -> codigos.add(no.asString()));
        return codigos;
    }

    private String jwt(HttpResponse<String> resposta) {
        assertThat(resposta.statusCode()).as(resposta.body()).isEqualTo(OK);
        return json(resposta).get("token").asString();
    }

    private static String cookie(HttpResponse<String> resposta) {
        String cabecalho = resposta.headers().allValues("set-cookie").stream()
            .filter(valor -> valor.startsWith("gefinx_renovacao="))
            .findFirst()
            .orElseThrow(() -> new AssertionError("sem Set-Cookie do token de renovação"));
        Matcher m = COOKIE.matcher(cabecalho);
        assertThat(m.find()).isTrue();
        return m.group(1);
    }

    private JsonNode json(HttpResponse<String> resposta) {
        return objectMapper.readTree(resposta.body());
    }

    private HttpResponse<String> enviar(String metodo, String caminho, String jwt, String corpo) {
        HttpRequest.Builder builder = HttpRequest.newBuilder()
            .uri(URI.create("http://localhost:" + porta + caminho))
            .header("Content-Type", "application/json")
            .method(metodo, corpo == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(corpo));
        if (jwt != null) {
            builder.header("Authorization", "Bearer " + jwt);
        }
        return mandar(builder.build());
    }

    private HttpResponse<String> mandar(HttpRequest requisicao) {
        try {
            return clienteHttp.send(requisicao, HttpResponse.BodyHandlers.ofString());
        } catch (InterruptedException excecao) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Requisição interrompida", excecao);
        } catch (java.io.IOException excecao) {
            throw new IllegalStateException("Falha ao chamar " + requisicao.uri(), excecao);
        }
    }
}
