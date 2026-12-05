# Logar rápido no CRICRI BR pelo jogo: o que falta (05/12/2026)

Pedido do CriCri: o botão "Logar no CRICRI BR" abre o jogo de um jeito rápido, sem os outros mods, entra numa sala do CRICRI BR, liga a conta e volta para o app, com uma tela de carregamento.

**Não foi feito nesta versão.** O servidor já tem o que precisa; quem não tem é o mod (o `CriCriServidor.dll`), e o fonte dele neste repositório está atrás do DLL que o app distribui. O que entrou na 0.3.7 está no fim deste arquivo.

## Como a conta liga hoje

1. **Pelo site** (`tools/ConectarBr.java`, contrato "Ligar com um toque"): `POST /api/mod/ligar/iniciar`, o app abre a página no navegador, a pessoa confirma, o app pergunta `POST /api/mod/ligar/resultado` e guarda a chave. É o botão Conectar / Logar no CRICRI BR.
2. **Sozinha no lobby** (`embutidos/CriCriServidor/src/AmigosCricriBr.cs`, `TiqueLigar` → `IniciarLigar` → `OlharChat` → `Resgatar`; contrato "Ligar pelo jogo, sem navegador"): 4 s depois de entrar num lobby do CRICRI BR, sem chave e com a conta do jogo logada, o mod chama `POST /api/mod/ligar/pelo-jogo/iniciar` com o código da sala e o ID da conta; o servidor manda o código numa linha particular do chat; o mod lê a linha, esconde e troca pela chave em `POST /api/mod/ligar/pelo-jogo/resgatar`. Só serve para conta **já verificada** (conta nova passa pela verificação do site de qualquer jeito).
3. **Na verificação** (`LigarNaVerificacao.cs`): conta nova, o link da verificação já leva o pedido de ligar.

O caminho 2 é o que o pedido quer acelerar. Ele exige a pessoa **dentro de uma sala do CRICRI BR**: é a conexão do jogo que prova de quem é a conta.

## Por que não dá só com o app

- O mod só entra em sala sozinho com um código que o servidor entrega **para quem já tem chave** (`Chegou` em `AmigosCricriBr.cs`: amigos, convites e fila, todos em `/api/mod/...` com `Authorization`). Sem chave não existe código, e o mod não cria sala nem escolhe a região sozinho.
- O mod não tem um modo "abrir só para ligar": não recebe nada do app dizendo isso e não avisa o app quando ligou (a chave é guardada no arquivo de sempre; o app só vê quando volta para a frente).
- O app não consegue fazer isso no lugar do mod: a prova do servidor é a conexão do jogo.
- O fonte de `embutidos/CriCriServidor` aqui é o 0.4.3; o DLL em `fusionApp/src/main/assets/mods` é o 0.4.9, com o sha256 preso no `mods.json` e no catálogo assinado. Recompilar daqui trocaria o mod publicado por um mais velho.

## O que precisa ser feito (no mod; o servidor fica como está)

**No app (CriCri Mods):**
- Um jeito de abrir o jogo "só para ligar": `BootstrapActivity` instala só `CriCriServidor.dll` e `CriCriConta.dll` nessa abertura (hoje `ModsManager.install` segue as chaves dos mods) e deixa um arquivo de pedido na pasta do jogo, por exemplo `BepInEx/config/cricri-ligar.pedido`, com a hora. Vale 5 minutos e uma abertura só.
- A tela "Ligando sua conta…" já existe (`view_ligando.xml`). Ela ficaria por cima até o mod avisar ou o tempo acabar.
- Na volta, com a chave guardada: "Conta ligada" (já existe) e a próxima abertura do jogo volta a instalar os mods ligados.

**No mod (CriCriServidor, a partir do fonte do 0.4.9):**
1. No menu principal, com o arquivo de pedido presente e sem chave: esperar o login do jogo terminar (`EOSManager.HasFinishedLoginFlow`), escolher a região CriCri BR e **criar uma sala particular** pelo caminho normal do jogo (o mesmo do botão CRIAR JOGO; nenhum pacote novo). Sala particular não aparece no PROCURAR e ninguém entra.
2. No lobby, o `TiqueLigar` de hoje faz o resto sem mudar nada (ele só espera 4 s; nesse modo pode cair para 1 s).
3. Com a chave guardada (ou depois de 3 falhas / 60 s): apagar o arquivo de pedido, sair da sala e voltar para o app (`Application.Quit` no Android devolve a tela ao app; se preferir, um Intent para `SelectorActivity`).
4. Conta do jogo sem login ou ainda não verificada: não tem como ligar por aqui. O mod apaga o pedido e fecha; o app mostra o caminho do site.

**No servidor: nada obrigatório.** As duas rotas de "Ligar pelo jogo" já aceitam qualquer sala desta cópia, inclusive uma particular com uma pessoa só. Conferir só duas coisas antes de ligar isso para todo mundo:
- o freio de `pelo-jogo/iniciar` (10 por 10 minutos por rede, 3 por conta) aguenta o uso pelo botão;
- uma sala criada e fechada em segundos não suja as listas (`/salas`, ranking, replays).

Se a sala particular incomodar, a alternativa é **uma rota nova**, e só então o servidor muda: `POST /api/mod/ligar/pelo-jogo/sala`, sem chave, que devolve o código de uma sala de espera própria do servidor (uma sala que não começa partida), com o mesmo freio por rede. O mod entraria nela com `CoJoinOnlineGameFromCode`, que ele já usa.

## Quanto tempo ganha

A abertura do jogo no celular é o que pesa (a primeira demora minutos por causa do BepInEx; as seguintes, dezenas de segundos). Tirar os outros mods economiza pouco; o ganho de verdade é a pessoa não precisar achar a região, criar sala e esperar. Não dá para ficar em segundo plano: o jogo precisa estar na frente para logar e conectar.

## O que a 0.3.7 faz

- No Início, sem a conta do CRICRI BR, o botão é **Logar no CRICRI BR**. Ele abre o caminho 1 (o site confirma no navegador), que não precisa abrir o jogo.
- A tela **Ligando sua conta…** fica por cima do app do toque até a chave chegar, com "Abrir site" (para quem voltou sem confirmar) e "Cancelar". Quando liga: **Conta ligada**, e fecha sozinha.
- Jogar uma partida no CRICRI BR continua ligando a conta sozinha, como antes.
