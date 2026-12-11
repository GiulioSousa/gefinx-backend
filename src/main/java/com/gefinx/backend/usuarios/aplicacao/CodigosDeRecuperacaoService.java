package com.gefinx.backend.usuarios.aplicacao;

import com.gefinx.backend.compartilhado.auditoria.Auditoria;
import com.gefinx.backend.usuarios.dominio.CodigoDeRecuperacao;
import com.gefinx.backend.usuarios.dominio.CodigosDeRecuperacao;
import com.gefinx.backend.usuarios.dominio.ControleDeSessoes;
import com.gefinx.backend.usuarios.dominio.ControleDeTentativasDeLogin;
import com.gefinx.backend.usuarios.dominio.NormalizadorDeUsuario;
import com.gefinx.backend.usuarios.dominio.RepositorioCodigosDeRecuperacao;
import com.gefinx.backend.usuarios.dominio.RepositorioTokensDeRenovacao;
import com.gefinx.backend.usuarios.dominio.RepositorioUsuario;
import com.gefinx.backend.usuarios.dominio.Usuario;
import com.gefinx.backend.usuarios.dominio.excecoes.CodigoDeRecuperacaoInvalidoException;
import com.gefinx.backend.usuarios.dominio.excecoes.CredenciaisInvalidasException;
import com.gefinx.backend.usuarios.dominio.excecoes.SenhaRecusadaException;
import com.gefinx.backend.usuarios.dominio.excecoes.TentativasExcedidasException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * A saída para quem esqueceu a senha, sem canal de envio: o usuário gera um conjunto de códigos
 * dentro da conta, guarda-os fora dela, e cada código troca a senha uma vez.
 */
@Service
public class CodigosDeRecuperacaoService {

    private final RepositorioUsuario repositorioUsuario;
    private final RepositorioCodigosDeRecuperacao repositorioCodigos;
    private final RepositorioTokensDeRenovacao repositorioTokens;
    private final PasswordEncoder codificadorDeSenha;
    private final ControleDeTentativasDeLogin controleDeTentativas;
    private final ControleDeSessoes controleDeSessoes;
    private final SecureRandom aleatorio = new SecureRandom();

    public CodigosDeRecuperacaoService(
        RepositorioUsuario repositorioUsuario,
        RepositorioCodigosDeRecuperacao repositorioCodigos,
        RepositorioTokensDeRenovacao repositorioTokens,
        PasswordEncoder codificadorDeSenha,
        ControleDeTentativasDeLogin controleDeTentativas,
        ControleDeSessoes controleDeSessoes
    ) {
        this.repositorioUsuario = repositorioUsuario;
        this.repositorioCodigos = repositorioCodigos;
        this.repositorioTokens = repositorioTokens;
        this.codificadorDeSenha = codificadorDeSenha;
        this.controleDeTentativas = controleDeTentativas;
        this.controleDeSessoes = controleDeSessoes;
    }

    /**
     * Gera um conjunto novo e anula o anterior inteiro. Devolve os códigos em claro, a única vez
     * em que eles existem fora da cabeça de quem os guardou.
     *
     * <p><b>Pede a senha</b>, e errá-la conta na trava por conta, como na troca de senha. Quem
     * tivesse só uma sessão roubada poderia, sem isso, gerar códigos para si e, com um deles,
     * trocar a senha e tomar a conta de vez.
     */
    @Transactional
    public List<String> gerar(Long usuarioId, String senha) {
        Usuario usuario = repositorioUsuario.buscarPorId(usuarioId)
            .orElseThrow(CredenciaisInvalidasException::new);

        var tentativa = controleDeTentativas.registrar(usuario.getUsuario());
        if (tentativa.bloqueado()) {
            Auditoria.LOG.warn("geracao de codigos bloqueada id={} liberaEm={}s", usuarioId, tentativa.segundosParaLiberar());
            throw new TentativasExcedidasException(tentativa.segundosParaLiberar());
        }
        if (!codificadorDeSenha.matches(senha, usuario.getSenhaHash())) {
            Auditoria.LOG.info("geracao de codigos recusada id={} motivo=senha-incorreta", usuarioId);
            throw new SenhaRecusadaException("senha", "A senha não confere");
        }
        controleDeTentativas.liberar(usuario.getUsuario());

        Instant agora = Instant.now();
        List<String> codigos = CodigosDeRecuperacao.gerar(aleatorio);
        repositorioCodigos.substituirDoUsuario(usuarioId, codigos.stream()
            .map(codigo -> new CodigoDeRecuperacao(hash(CodigosDeRecuperacao.normalizar(codigo)), usuarioId, agora, null))
            .toList());
        Auditoria.LOG.info("codigos de recuperacao gerados id={} quantidade={}", usuarioId, codigos.size());
        return codigos;
    }

    @Transactional(readOnly = true)
    public Situacao situacao(Long usuarioId) {
        return situacaoDe(repositorioCodigos.listarDoUsuario(usuarioId));
    }

    /**
     * Troca a senha com um código, sem a senha atual, e encerra todas as sessões, como a troca de
     * senha. A trava por conta do login é zerada: esta é também a saída de quem foi travado por
     * terceiro.
     *
     * <p><b>Errar aqui não conta na trava por conta</b>, de propósito. Se contasse, quem quisesse
     * atrapalhar travaria o login e a recuperação juntos, e a saída deixaria de existir. O que
     * segura a força bruta é o tamanho do código (ver {@link CodigosDeRecuperacao}), com o limite
     * por endereço como segunda barreira.
     *
     * <p>As duas consultas correm sempre, achando ou não o usuário, para o tempo de resposta não
     * dizer quais contas existem.
     */
    @Transactional
    public SenhaRecuperada recuperar(String nomeDeUsuario, String codigoDigitado, String novaSenha) {
        String usuarioNormalizado = NormalizadorDeUsuario.normalizar(nomeDeUsuario);
        String simbolos = CodigosDeRecuperacao.normalizar(codigoDigitado);

        Optional<CodigoDeRecuperacao> codigo = simbolos == null
            ? Optional.empty()
            : repositorioCodigos.buscarPorHash(hash(simbolos));
        Optional<Usuario> encontrado = repositorioUsuario.buscarPorUsuario(usuarioNormalizado);

        String motivo = motivoDaRecusa(encontrado, codigo);
        if (motivo != null) {
            Auditoria.LOG.info("recuperacao recusada usuario={} motivo={}", Auditoria.seguro(usuarioNormalizado), motivo);
            throw new CodigoDeRecuperacaoInvalidoException();
        }
        Usuario usuario = encontrado.get();

        Instant marca = Instant.now().truncatedTo(ChronoUnit.MILLIS);
        if (!repositorioCodigos.marcarUsado(codigo.get().hash(), marca)) {
            Auditoria.LOG.info("recuperacao recusada id={} motivo=codigo-usado-em-paralelo", usuario.getId());
            throw new CodigoDeRecuperacaoInvalidoException();
        }

        repositorioUsuario.alterarSenha(usuario.getId(), codificadorDeSenha.encode(novaSenha));
        controleDeSessoes.encerrarTodasAte(usuario.getId(), marca);
        repositorioTokens.excluirDoUsuario(usuario.getId());
        controleDeTentativas.liberar(usuario.getUsuario());

        int restantes = situacaoDe(repositorioCodigos.listarDoUsuario(usuario.getId())).restantes();
        Auditoria.LOG.info("senha recuperada id={} codigosRestantes={} sessoes=encerradas", usuario.getId(), restantes);
        return new SenhaRecuperada(usuario, marca, restantes);
    }

    private static String motivoDaRecusa(Optional<Usuario> usuario, Optional<CodigoDeRecuperacao> codigo) {
        if (usuario.isEmpty()) {
            return "conta-inexistente";
        }
        if (codigo.isEmpty() || !codigo.get().usuarioId().equals(usuario.get().getId())) {
            return "codigo-incorreto";
        }
        if (!codigo.get().disponivel()) {
            return "codigo-ja-usado";
        }
        return null;
    }

    private static Situacao situacaoDe(List<CodigoDeRecuperacao> codigos) {
        int restantes = (int) codigos.stream().filter(CodigoDeRecuperacao::disponivel).count();
        Instant geradosEm = codigos.stream()
            .map(CodigoDeRecuperacao::geradoEm)
            .max(Comparator.naturalOrder())
            .orElse(null);
        return new Situacao(codigos.size(), restantes, geradosEm);
    }

    private static String hash(String simbolos) {
        return ResumoSha256.de(simbolos);
    }

    /**
     * @param total     do conjunto atual, usados inclusive; zero se nunca houve um
     * @param geradosEm {@code null} se nunca houve um conjunto
     */
    public record Situacao(int total, int restantes, Instant geradosEm) {
    }

    /**
     * @param sessoesValidasApos a marca nova: só vale token emitido depois dela
     * @param codigosRestantes   para a tela avisar quando estiverem acabando
     */
    public record SenhaRecuperada(Usuario usuario, Instant sessoesValidasApos, int codigosRestantes) {
    }
}
