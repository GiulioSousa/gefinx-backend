-- Tokens de renovação: o par do JWT curto. O JWT continua autenticando cada requisição, mas passa
-- a durar minutos, e é este token, guardado num cookie HttpOnly que o JavaScript não lê, que emite
-- um JWT novo quando o anterior vence.
--
-- Guarda-se só o hash (SHA-256, em hexadecimal) do token: quem ler esta tabela não consegue
-- renovar sessão alguma. O token em claro existe só no cookie do navegador.
--
-- Cada renovação troca o token por outro (rotação). O usado não é apagado: fica marcado com
-- `substituido_em`, para que, se aparecer de novo, se saiba que foi copiado, e a sessão inteira
-- seja encerrada. Todos os tokens de um mesmo login compartilham a coluna `sessao`.
--
-- Nada aqui mexe em dado já gravado. A V21 estava reservada ao orçamento mensal, que continua na
-- fila e passa para a próxima.
CREATE TABLE tokens_de_renovacao (
    hash VARCHAR(64) PRIMARY KEY,
    usuario_id BIGINT NOT NULL REFERENCES usuarios(id) ON DELETE CASCADE,
    -- O login de onde o token descende. Encerrar a sessão é apagar todas as linhas dela.
    sessao UUID NOT NULL,
    -- O instante do login, repetido em cada token da sessão: é dele que conta o teto de 90 dias.
    sessao_iniciada_em TIMESTAMP NOT NULL,
    emitido_em TIMESTAMP NOT NULL,
    -- Já com o teto aplicado: o menor entre a inatividade a partir da emissão e o teto da sessão.
    expira_em TIMESTAMP NOT NULL,
    substituido_em TIMESTAMP,
    CONSTRAINT ck_tokens_de_renovacao_hash CHECK (hash ~ '^[0-9a-f]{64}$'),
    CONSTRAINT ck_tokens_de_renovacao_prazo CHECK (expira_em > emitido_em)
);

CREATE INDEX idx_tokens_de_renovacao_usuario ON tokens_de_renovacao (usuario_id);
CREATE INDEX idx_tokens_de_renovacao_sessao ON tokens_de_renovacao (sessao);
