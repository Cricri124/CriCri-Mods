# Dados de Nível da conta

Leitura local em 04/12/2026. Não foram feitas chamadas com conta real nem alterações no servidor.

## O que existe

| Origem | Campos utilizados | Regra |
| --- | --- | --- |
| `GET /api/mod/conta` | `nick`, `codigoDeAmigo`, `nivel`, `xp`, `xpDoNivel`, `xpDoProximo` | XP total e limites absolutos; não inventar curva de XP |
| Mesma resposta | `ranking.deSempre`, `ranking.daSemana`, `faltaDeSempre`, `faltaDaSemana` | `daSemana = s.PosicaoDoMes`: mostrar **Ranking do mês**; posição nula não é zero |
| Mesma resposta | `numeros`: partidas, vitórias, taxa, abates, tarefas, mortes, expulsões, partidas/vitórias de impostor | Objeto nulo = ainda sem números; valores ausentes não viram zero |
| Mesma resposta | `raros`: pontos, vezes, posição, último, códigos | Pontos de códigos raros, nunca pontos da live |
| Mesma resposta | `sorteio.codigos`, `sorteio.chance` | Preservar porcentagem textual do servidor |
| Mesma resposta | `selo`, `canal`, `tag`, `nomeNoRanking` | Texto puro; canal não é URL; não mostrar identificador interno |
| `GET /api/mod/fila` | `fila.estado`, `nick`, `posicao`, `total`, `chance`, `pontos` | Já consumidos por `tools/BolhaDaFila.java`; chance é fração; sem fila não há saldo global comprovado |

Fontes: `C:/Users/chris/CRICRI-BR/docs/CONTRATO-DO-MOD-CRICRI.md`, seção Conta e ranking no jogo; `src/CricriBr.Contas/SiteDaApiDoModConta.cs`, método `ContaNoMod`; `embutidos/CriCriServidor/src/ContaCricriBr.cs`; `fusionApp/.../tools/BolhaDaFila.java`, `FilaBr.java`, `TwitchBr.java`.

## Diferença entre esta cópia do servidor e o app

O contrato e o roteador desta cópia do servidor incluem conta/ranking, mas não documentam/implementam `/api/mod/fila`, `/api/mod/fila/aovivo`, `/api/mod/fila/entrar` nem o vínculo Twitch que o app já consome. A resposta `ContaNoMod` desta cópia também não inclui `twitch`. Isso não comprova o estado do servidor publicado. Os fluxos existentes são preservados; a nova tela aceita indisponibilidade parcial, sem inventar resposta.

## O que o servidor precisaria esclarecer ou enviar

- **Saldo de live fora da fila:** não há campo comprovado para um saldo permanente. Hoje só é possível mostrar `fila.pontos` quando há fila e o campo existe. A tela diz quando os pontos não vieram.
- **Histórico/origem dos pontos, próxima recompensa, benefícios do rank e tempo até a vez:** nenhum contrato encontrado. Não há cards, contagem regressiva nem benefícios fictícios para isso.
- **Período explícito do ranking:** `daSemana` recebe `PosicaoDoMes` nesta resposta. A tela usa Ranking do mês conforme solicitado. O servidor deveria alinhar o contrato, o nome do campo e as mensagens de elegibilidade; o app não reescreve a mensagem enviada em `faltaDaSemana`.
- **Fila/Twitch nesta árvore:** trazer para o contrato e para o código do servidor a implementação já esperada pelo app, incluindo null, campos opcionais e códigos HTTP. Não criar outra rota no launcher para contornar a diferença.
- **XP inválido/limite ausente:** se não vierem os dois limites ou o próximo não superar o atual, o app mostra somente o nível/XP recebido, sem barra calculada.

Campos ausentes, `null`, respostas antigas, falha de rede e 404 têm estados diferentes. Zero só aparece quando foi enviado como número. Sem chave, a tela orienta abrir Conta. Autorização recusada não apaga chave nem dados do login do Among Us.
