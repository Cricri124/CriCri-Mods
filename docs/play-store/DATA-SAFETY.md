# Formulário de Segurança dos dados (Data Safety) — RASCUNHO das respostas

06/12/2026. Base: o código do app (rotas em `tools/*Br.java`, `LinkDaFila`, `AvisoDeLive`, `ContaNivelRepositorio`, `Conta`) e a regra
da Play de que código de terceiros que roda no app entra no formulário (o Among Us roda no nosso processo). "Coletado" = sai do
aparelho. Respostas DELE na hora de preencher; aqui está o que o código faz hoje.

## Perguntas gerais

| Pergunta | Resposta | Por quê |
|---|---|---|
| Coleta ou compartilha dados? | **Sim** | conta CRICRI BR/fila (app) + o que o jogo coleta |
| Criptografados em trânsito? | **Sim** | só HTTPS no app; o jogo também usa HTTPS |
| A pessoa pode pedir para apagar? | **Sim** | suporte do CRICRI BR; desinstalar apaga o local |
| Revisão independente de segurança? | Não | — |

## Dados — parte do APP (CriCri Mods)

| Tipo (categoria da Play) | Coletado | Compartilhado | Opcional? | Finalidade |
|---|---|---|---|---|
| IDs de usuário (chave da conta CRICRI BR; id da conta do jogo na Comunidade do Replay) | Sim | Não | **Sim** (só quem conecta/abre a Comunidade) | Funcionalidade do app, gerenciamento da conta |
| Nome de usuário/nick (perfil); o ID e o nome do canal do YouTube ligado pelo chat da live | Sim | Não | Sim | Funcionalidade do app |
| Interações no app (entrar na fila da live; quantas partidas jogou nela; a data de quem esperou e não jogou, 14 dias) | Sim | Não | Sim | Funcionalidade do app |
| Mensagens no jogo / outros conteúdos gerados pelo usuário (ideias do /ia: só o texto vai para a IA da Anthropic, prestadora de serviço; chat e denúncias nas salas do CRICRI BR; lidos pela moderação, inclusive ao vivo; chat guardado 30 dias, o que virar denúncia ou punição (trecho do chat e replay) enquanto o caso estiver aberto ou a punição durar) | Sim | Não | **Sim** (só quem joga nas salas do CRICRI BR) | Funcionalidade do app; segurança, conformidade e prevenção de fraudes (moderação) |
| Registros de falha | **Não** (só se a pessoa mandar, pelo app de mensagens que ela escolher — envio iniciado pelo usuário) | — | — | — |
| Áudio (gravação do replay) | **Não** (processado no aparelho, vai para a galeria dela) | — | — | — |

## Dados — parte do JOGO (Among Us rodando dentro do app)

Prudência: declarar o que a ficha do Among Us declara (lida em 06/12/2026): histórico de compras, IDs do aparelho ou outros IDs, e-mail
(opcional), IDs de usuário, registros de falha, interações no app e outros conteúdos gerados pelo usuário (chat). Finalidade: as do
jogo (funcionalidade, análise, anúncios do jogo). **Confirmar com a ficha do Among Us no dia de preencher** — ela muda.

⚠️ Se o mod de Otimização desliga os anúncios do jogo (`AdsManager.InitLevelPlay`, peça antiga), o app passa a não exibir anúncios do
jogo; mesmo assim, os SDKs do jogo estão no processo. Responder "Contém anúncios: Não" só vale para o APP; se a revisão considerar os
anúncios do jogo, a resposta muda. Pergunta para ele + All Of Us (o Starlight declara anúncios porque tem os DELE).
