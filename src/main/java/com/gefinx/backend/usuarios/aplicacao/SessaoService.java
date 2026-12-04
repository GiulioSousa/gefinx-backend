package com.gefinx.backend.usuarios.aplicacao;

import com.gefinx.backend.compartilhado.auditoria.Auditoria;
import com.gefinx.backend.usuarios.dominio.ControleDeSessoes;
import com.gefinx.backend.usuarios.dominio.RepositorioTokensDeRenovacao;
import com.gefinx.backend.usuarios.dominio.RepositorioUsuario;
import com.gefinx.backend.usuarios.dominio.TokenDeRenovacao;
import com.gefinx.backend.usuarios.dominio.Usuario;
import com.gefinx.backend.usuarios.dominio.excecoes.RenovacaoConcorrenteException;
import com.gefinx.backend.usuarios.dominio.excecoes.SessaoExpiradaException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.UUID;

/**
 * O ciclo do token de renovação: nasce no login, é trocado a cada renovação e morre no "Sair".
 *
 * <p>O JWT, que autentica as requisições, não passa por aqui: quem o emite é o controller, com o
 * usuário que este serviço devolve. Este serviço cuida só do que vai para o cookie.
 */
@Service
public class SessaoService {

    /** 256 bits: adivinhar um token válido está fora de alcance, e por isso basta o hash simples. */
    private static final int BYTES_DO_TOKEN = 32;

    private final RepositorioTokensDeRenovacao repositorioTokens;
    private final RepositorioUsuario repositorioUsuario;
    private final ControleDeSessoes controleDeSessoes;
    private final PropriedadesSessao propriedades;
    private final SecureRandom aleatorio = new SecureRandom();

    public SessaoService(
        RepositorioTokensDeRenovacao repositorioTokens,
        RepositorioUsuario repositorioUsuario,
        ControleDeSessoes controleDeSessoes,
        PropriedadesSessao propriedades
    ) {
        this.repositorioTokens = repositorioTokens;
        this.repositorioUsuario = repositorioUsuario;
        this.controleDeSessoes = controleDeSessoes;
        this.propriedades = propriedades;
    }

    /**
     * Abre uma sessão nova, depois de um login ou de uma troca de senha.
     *
     * <p>Aproveita para apagar os tokens vencidos do usuário. É o único momento em que a tabela
     * cresce por um caminho novo, e o login é raro o bastante para a limpeza não pesar.
     *
     * @param agora o instante de emissão. A troca de senha passa um instante logo depois da marca
     *              de revogação, para o token novo não morrer junto com os antigos
     */
    @Transactional
    public SessaoAtiva iniciar(Usuario usuario, Instant agora) {
        repositorioTokens.excluirVencidos(usuario.getId(), agora);
        return emitir(usuario, UUID.randomUUID(), agora, agora);
    }

    @Transactional(noRollbackFor = SessaoExpiradaException.class)
    public SessaoAtiva renovar(String tokenEmClaro) {
        return renovar(tokenEmClaro, Instant.now());
    }

    /**
     * Troca o token apresentado por um novo e devolve o usuário, para o JWT novo.
     *
     * <p><b>O {@code noRollbackFor} é parte da regra.</b> Ao detectar um token copiado, a sessão é
     * apagada e a exceção sobe em seguida. Sem ele, a exceção desfaria a exclusão, e a sessão
     * roubada continuaria viva.
     */
    @Transactional(noRollbackFor = SessaoExpiradaException.class)
    public SessaoAtiva renovar(String tokenEmClaro, Instant agora) {
        if (tokenEmClaro == null || tokenEmClaro.isBlank()) {
            throw new SessaoExpiradaException();
        }

        String hash = hash(tokenEmClaro);
        TokenDeRenovacao token = repositorioTokens.buscarPorHash(hash)
            .orElseThrow(SessaoExpiradaException::new);

        switch (token.situacaoEm(agora)) {
            case REUSADO -> {
                repositorioTokens.excluirSessao(token.sessao());
                Auditoria.LOG.warn(
                    "token de renovacao reusado usuario={} sessao={} sessao=encerrada",
                    token.usuarioId(), token.sessao()
                );
                throw new SessaoExpiradaException();
            }
            case CONCORRENTE -> throw new RenovacaoConcorrenteException();
            case EXPIRADO -> {
                repositorioTokens.excluirSessao(token.sessao());
                throw new SessaoExpiradaException();
            }
            case VALIDO -> {
                // continua abaixo
            }
        }

        // "Encerrar sessões" e a troca de senha gravam a marca de revogação. O token de
        // renovação obedece a ela como o JWT: emitido antes da marca, não vale mais.
        if (!controleDeSessoes.sessaoValida(token.usuarioId(), token.emitidoEm())) {
            repositorioTokens.excluirSessao(token.sessao());
            throw new SessaoExpiradaException();
        }

        Usuario usuario = repositorioUsuario.buscarPorId(token.usuarioId())
            .orElseThrow(SessaoExpiradaException::new);

        if (!repositorioTokens.marcarSubstituido(hash, agora)) {
            throw new RenovacaoConcorrenteException();
        }

        return emitir(usuario, token.sessao(), token.sessaoIniciadaEm(), agora);
    }

    /**
     * O "Sair": apaga a sessão inteira de onde o token veio. Token desconhecido ou ausente não é
     * erro, porque o resultado que se queria, não ter sessão, já está dado.
     */
    @Transactional
    public void encerrar(String tokenEmClaro) {
        if (tokenEmClaro == null || tokenEmClaro.isBlank()) {
            return;
        }
        repositorioTokens.buscarPorHash(hash(tokenEmClaro)).ifPresent(token -> {
            repositorioTokens.excluirSessao(token.sessao());
            Auditoria.LOG.info("sessao encerrada usuario={} sessao={}", token.usuarioId(), token.sessao());
        });
    }

    private SessaoAtiva emitir(Usuario usuario, UUID sessao, Instant sessaoIniciadaEm, Instant agora) {
        String tokenEmClaro = gerarToken();
        Instant expiraEm = TokenDeRenovacao.prazo(sessaoIniciadaEm, agora, propriedades.inatividade(), propriedades.teto());

        repositorioTokens.salvar(new TokenDeRenovacao(
            hash(tokenEmClaro), usuario.getId(), sessao, sessaoIniciadaEm, agora, expiraEm, null
        ));
        return new SessaoAtiva(usuario, tokenEmClaro, expiraEm);
    }

    private String gerarToken() {
        byte[] bytes = new byte[BYTES_DO_TOKEN];
        aleatorio.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    /**
     * SHA-256, sem sal e sem custo, ao contrário da senha. A senha precisa de BCrypt porque é
     * escolhida por gente e cabe num dicionário; este token é aleatório, com 256 bits, e não há
     * dicionário que o alcance. Um hash rápido também deixa buscá-lo pelo índice.
     */
    static String hash(String tokenEmClaro) {
        try {
            byte[] resumo = MessageDigest.getInstance("SHA-256")
                .digest(tokenEmClaro.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(resumo);
        } catch (NoSuchAlgorithmException excecao) {
            throw new IllegalStateException("SHA-256 indisponível na JVM", excecao);
        }
    }

    /**
     * @param tokenDeRenovacao em claro, só para o cookie; o banco guarda o hash
     * @param expiraEm         o prazo do token, que vira o {@code Max-Age} do cookie
     */
    public record SessaoAtiva(Usuario usuario, String tokenDeRenovacao, Instant expiraEm) {
    }
}
