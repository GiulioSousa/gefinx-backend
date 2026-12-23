# Changelog

## [0.4.0](https://github.com/GiulioSousa/gefinx-backend/compare/v0.3.0...v0.4.0) (2026-12-23)


### Funcionalidades

* **financas:** tira a abertura de conta das receitas do relatorio ([9ba06ca](https://github.com/GiulioSousa/gefinx-backend/commit/9ba06ca8b53b42acc82317268abc6b4277e0865c))
* **financas:** traz a media dos meses anteriores em cada categoria ([0959509](https://github.com/GiulioSousa/gefinx-backend/commit/09595091d3bd5cc87f4f35f8b3841c1a17f8414a))
* **planejamento:** leva o dizimo nao pago para o mes seguinte ([5f9508a](https://github.com/GiulioSousa/gefinx-backend/commit/5f9508afcb3a25662e1c001deeea89612a2392e1))
* **planejamento:** projeta o mes e conta a pontualidade e o dizimo por mes ([47ae565](https://github.com/GiulioSousa/gefinx-backend/commit/47ae56515d4945702f3dcd1ee35c241c711f765d))

## [0.3.0](https://github.com/GiulioSousa/gefinx-backend/compare/v0.2.0...v0.3.0) (2026-12-04)

Etiquetas, dízimo e sessão renovada por cookie. As despesas planejadas aceitam até três
etiquetas. O dízimo do mês é calculado a partir das receitas, menos as despesas das categorias
escolhidas, vence no último dia do mês, entra no plano antes das despesas e pode ser pago em frações.
A sessão passa a viver num token de renovação guardado num cookie `HttpOnly`, trocado a cada uso e
com detecção de cópia, e o JWT passa a durar 15 minutos. Traz as migrations `V19` a `V21` e muda
as APIs das etiquetas e da autenticação: requer o frontend 0.3.0.

### ⚠ BREAKING CHANGES

* **planejamento:** a API de despesas planejadas troca o campo etiquetaId por etiquetaIds, uma lista de ate tres ids, na requisicao e nas respostas da despesa, do plano e do historico de pagas.

### Funcionalidades

* **auth:** renova a sessao por token em cookie httponly ([3ffc2c8](https://github.com/GiulioSousa/gefinx-backend/commit/3ffc2c8ce443b7e85c7e49732db47049518ceeb0))
* **planejamento:** calcula o dizimo do mes e aceita pagamento em fracoes ([ba320db](https://github.com/GiulioSousa/gefinx-backend/commit/ba320db898399a061738f307c8d6bba9eb9334a3))
* **planejamento:** cobre o dizimo antes das despesas e sem meta propria ([6cec9af](https://github.com/GiulioSousa/gefinx-backend/commit/6cec9afbf85710eaeaeedc5f09b67795fe331ba0))
* **planejamento:** permite ate tres etiquetas por despesa planejada ([408ce0a](https://github.com/GiulioSousa/gefinx-backend/commit/408ce0aa93dcf7ce7b3ab777e3fb1955541a029e))

## [0.2.0](https://github.com/GiulioSousa/gefinx-backend/compare/v0.1.0...v0.2.0) (2026-11-09)

Custo diário na meta, e uma meta que acompanha cada lançamento. A meta diária passa a somar o
gasto do dia a dia: a média dos últimos 30 dias de cada categoria escolhida, como alimentação e
combustível, dividida pelos dias em que houve gasto nela. Ela deixa de ficar parada durante o dia e
é recalculada a cada transação, e o plano passa a informar as receitas de hoje no lugar do ganho do
dia. Traz a migration `V18` e muda a resposta de `/api/planejamento`: requer o frontend 0.2.0.

### ⚠ BREAKING CHANGES

* **planejamento:** GET /api/planejamento deixa de ter saldoDeOntem, ganhoDeHoje e restanteHoje, e ganha receitasDeHoje e custoDiario.

### Funcionalidades

* **db:** cria a tabela das categorias do custo diario ([87d14e1](https://github.com/GiulioSousa/gefinx-backend/commit/87d14e177be9de197bd20294bd2ef66ed7173f37))
* **planejamento:** calcula a media do custo diario pelos dias com gasto ([75e30b1](https://github.com/GiulioSousa/gefinx-backend/commit/75e30b192873e12403a239620a5590381d5b140d))
* **planejamento:** soma o custo diario a meta e a faz acompanhar cada lancamento ([d347f25](https://github.com/GiulioSousa/gefinx-backend/commit/d347f2580f5c7d3fcc602faf9f1edd7bbaf4bae5))

## [0.1.0](https://github.com/GiulioSousa/gefinx-backend/releases/tag/v0.1.0) (2026-11-09)

Primeira versão marcada do GeFinX. Reúne a base construída até aqui: API REST multiusuário em
Spring Boot 4 organizada por bounded context, PostgreSQL com credenciais separadas para migração e
execução, e o planejamento de despesas com meta diária de ganhos.

### Funcionalidades

* **usuarios:** login por nome de usuário com JWT, troca de senha, encerramento de todas as sessões e limite de tentativas por conta e por origem
* **financas:** contas com saldo individual e consolidado, transferência entre contas e bloqueio de saldo negativo em qualquer dia
* **transacoes:** listagem paginada e filtrável, com o tipo da transação amarrado ao da categoria
* **saldo:** recorte do saldo por período com `dataInicio` e `dataFim`
* **planejamento:** despesas planejadas com meta diária de ganhos, pagamento que lança a transação, recorrência semanal ou mensal, parcelamento, etiquetas, feriados e dias sem trabalho
* **financas:** relatório mensal de receitas, despesas e categorias
* **db:** roles separadas para o Flyway e para a aplicação, índices e restrições de integridade no banco
* **operacao:** health check em porta própria, trilha de auditoria e formato uniforme de erro
