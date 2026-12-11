-- Códigos de recuperação: a saída para quem esqueceu a senha, ou foi travado por terceiro, sem
-- depender de um canal de envio que o projeto não tem. O próprio usuário gera um conjunto, já
-- dentro da conta, e o guarda fora dela; cada código troca a senha uma vez, sem a senha atual.
--
-- Guarda-se só o hash (SHA-256, em hexadecimal) do código normalizado, como nos tokens de
-- renovação: quem ler esta tabela não consegue recuperar conta alguma. O código em claro aparece
-- uma vez, na tela de quem o gerou.
--
-- O código usado não é apagado: fica marcado com `usado_em`, para a tela dizer quantos restam
-- do conjunto. Gerar um conjunto novo apaga o anterior inteiro.
--
-- Nada aqui mexe em dado já gravado. A V22 estava reservada ao orçamento mensal, que continua na
-- fila e passa para a próxima.
CREATE TABLE codigos_de_recuperacao (
    hash VARCHAR(64) PRIMARY KEY,
    usuario_id BIGINT NOT NULL REFERENCES usuarios(id) ON DELETE CASCADE,
    gerado_em TIMESTAMP NOT NULL,
    usado_em TIMESTAMP,
    CONSTRAINT ck_codigos_de_recuperacao_hash CHECK (hash ~ '^[0-9a-f]{64}$'),
    CONSTRAINT ck_codigos_de_recuperacao_uso CHECK (usado_em IS NULL OR usado_em >= gerado_em)
);

CREATE INDEX idx_codigos_de_recuperacao_usuario ON codigos_de_recuperacao (usuario_id);
