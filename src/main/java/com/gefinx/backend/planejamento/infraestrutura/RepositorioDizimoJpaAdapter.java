package com.gefinx.backend.planejamento.infraestrutura;

import com.gefinx.backend.planejamento.dominio.RepositorioDizimo;
import org.springframework.stereotype.Repository;

import java.time.YearMonth;
import java.util.Collection;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

@Repository
public class RepositorioDizimoJpaAdapter implements RepositorioDizimo {

    private final DizimoSpringDataRepository dizimoRepository;
    private final CategoriaDeduzidaDoDizimoSpringDataRepository categoriasRepository;
    private final PagamentoDoDizimoSpringDataRepository pagamentosRepository;

    public RepositorioDizimoJpaAdapter(
        DizimoSpringDataRepository dizimoRepository,
        CategoriaDeduzidaDoDizimoSpringDataRepository categoriasRepository,
        PagamentoDoDizimoSpringDataRepository pagamentosRepository
    ) {
        this.dizimoRepository = dizimoRepository;
        this.categoriasRepository = categoriasRepository;
        this.pagamentosRepository = pagamentosRepository;
    }

    @Override
    public Optional<YearMonth> inicio(Long usuarioId) {
        return dizimoRepository.findById(usuarioId).map(dizimo -> YearMonth.from(dizimo.getInicio()));
    }

    @Override
    public void definirInicio(Long usuarioId, YearMonth inicio) {
        if (inicio == null) {
            dizimoRepository.deleteById(usuarioId);
            return;
        }
        dizimoRepository.save(new DizimoJpaEntity(usuarioId, inicio.atDay(1)));
    }

    @Override
    public Set<Long> categoriasDeduzidas(Long usuarioId) {
        return categoriasRepository.findByUsuarioId(usuarioId).stream()
            .map(CategoriaDeduzidaDoDizimoJpaEntity::getCategoriaId)
            .collect(Collectors.toUnmodifiableSet());
    }

    @Override
    public void substituirCategoriasDeduzidas(Long usuarioId, Set<Long> categoriaIds) {
        categoriasRepository.apagarDoUsuario(usuarioId);
        categoriasRepository.saveAll(categoriaIds.stream()
            .map(categoriaId -> new CategoriaDeduzidaDoDizimoJpaEntity(categoriaId, usuarioId))
            .toList());
    }

    @Override
    public void registrarPagamento(Long usuarioId, Long transacaoId, YearMonth mes) {
        pagamentosRepository.save(new PagamentoDoDizimoJpaEntity(transacaoId, usuarioId, mes.atDay(1)));
    }

    @Override
    public Map<Long, YearMonth> pagamentos(Long usuarioId) {
        return pagamentosRepository.findByUsuarioId(usuarioId).stream()
            .collect(Collectors.toUnmodifiableMap(
                PagamentoDoDizimoJpaEntity::getTransacaoId,
                pagamento -> YearMonth.from(pagamento.getMes())
            ));
    }

    @Override
    public Set<Long> filtrarPagamentos(Long usuarioId, Collection<Long> transacaoIds) {
        if (transacaoIds.isEmpty()) {
            return Set.of();
        }
        return new HashSet<>(pagamentosRepository.buscarPagamentosEntre(usuarioId, transacaoIds));
    }
}
