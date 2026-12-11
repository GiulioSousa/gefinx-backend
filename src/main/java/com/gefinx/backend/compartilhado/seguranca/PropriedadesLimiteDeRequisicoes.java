package com.gefinx.backend.compartilhado.seguranca;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * @param login         tentativas por endereço de origem, aplicadas no filtro
 * @param loginPorConta tentativas por conta alvo, aplicadas no caso de uso — o filtro
 *                      não enxerga o corpo da requisição, onde o nome de usuário vem
 * @param renovacao     renovações de sessão por endereço de origem, aplicadas no filtro. Adivinhar
 *                      um token de 256 bits não é o risco; o limite existe porque a rota é pública
 *                      e cada chamada consulta o banco
 * @param recuperacao   recuperações de senha por endereço de origem, aplicadas no filtro. Não há
 *                      par por conta, de propósito: ver {@code CodigosDeRecuperacaoService#recuperar}
 */
@ConfigurationProperties(prefix = "gefinx.limite-requisicoes")
public record PropriedadesLimiteDeRequisicoes(
    Politica login, Politica loginPorConta, Politica renovacao, Politica recuperacao
) {

    /**
     * @param tentativas quantas requisições são permitidas dentro da janela
     * @param janela     intervalo após o qual as tentativas são restauradas
     */
    public record Politica(int tentativas, Duration janela) {
    }
}
