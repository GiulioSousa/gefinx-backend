-- Dízimo: 10% das receitas do mês, menos as despesas das categorias escolhidas, com vencimento no
-- último dia do próprio mês e pago em frações. O valor não é guardado: é calculado a cada leitura
-- a partir das transações, e por isso uma receita lançada com data passada reabre o mês.
--
-- Guarda-se só o que o cálculo não tem como saber: desde quando o dízimo vale, quais despesas
-- descontam, e quais transações são frações pagas.
--
-- Nada aqui mexe em dado já gravado. A V20 estava reservada ao orçamento mensal, que continua
-- na fila e passa para a próxima.

-- A ativação, uma linha por usuário. Sem linha, não há dízimo. O início é sempre o primeiro dia
-- do mês: o dízimo é por mês, e um dia no meio dele não teria significado.
CREATE TABLE dizimo (
    usuario_id BIGINT PRIMARY KEY REFERENCES usuarios(id) ON DELETE CASCADE,
    inicio DATE NOT NULL,
    CONSTRAINT ck_dizimo_inicio_no_primeiro_dia CHECK (EXTRACT(DAY FROM inicio) = 1)
);

-- As categorias de despesa que descontam da base. Escolhidas uma a uma, como as do custo diário
-- (V18): uma categoria nova não baixa o dízimo sem ninguém marcá-la. A chave composta amarra a
-- marca ao dono da categoria, e o CASCADE a leva junto quando a categoria é excluída.
CREATE TABLE categorias_deduzidas_do_dizimo (
    categoria_id BIGINT PRIMARY KEY,
    usuario_id BIGINT NOT NULL,
    CONSTRAINT fk_categoria_deduzida_do_dizimo FOREIGN KEY (categoria_id, usuario_id)
        REFERENCES categorias (id, usuario_id) ON DELETE CASCADE
);

CREATE INDEX idx_categorias_deduzidas_do_dizimo_usuario ON categorias_deduzidas_do_dizimo (usuario_id);

-- Alvo da chave composta abaixo: (id, usuario_id) ainda não era referenciável em transacoes.
ALTER TABLE transacoes ADD CONSTRAINT uq_transacoes_id_usuario UNIQUE (id, usuario_id);

-- Cada fração paga é uma transação de despesa, e esta linha diz de que mês ela é. A transação é
-- a prova do pagamento, como em despesas_planejadas (V12): o CASCADE faz excluí-la desfazer a
-- fração. A chave composta impede ligar a transação de outra pessoa.
CREATE TABLE pagamentos_do_dizimo (
    transacao_id BIGINT PRIMARY KEY,
    usuario_id BIGINT NOT NULL,
    mes DATE NOT NULL,
    CONSTRAINT fk_pagamento_do_dizimo_transacao FOREIGN KEY (transacao_id, usuario_id)
        REFERENCES transacoes (id, usuario_id) ON DELETE CASCADE,
    CONSTRAINT ck_pagamentos_do_dizimo_mes_no_primeiro_dia CHECK (EXTRACT(DAY FROM mes) = 1)
);

CREATE INDEX idx_pagamentos_do_dizimo_usuario ON pagamentos_do_dizimo (usuario_id);
