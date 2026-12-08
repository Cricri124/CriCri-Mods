# Plano do teste fechado (conta pessoal: 12 testadores por 14 dias)

06/12/2026. Regra (answer/14151465): conta pessoal criada depois de 13/11/2023 só pede produção depois de um teste fechado com **pelo
menos 12 testadores inscritos SEM interrupção por 14 dias**. Contar com folga: convidar **20**, porque quem sai da lista zera a conta dele.

## Antes do dia 1 (DELE)

1. Conta do Play Console (pessoal, US$ 25), identidade verificada, telefone e e-mail verificados.
2. Criar o app `br.com.cricribr.mods` (o pacote já registrado na verificação de desenvolvedor) e escolher a chave (CANAIS-E-MIGRACAO.md,
   opção A recomendada: enviar a chave do site por PEPK).
3. Gerar a chave de UPLOAD dele (`keytool -genkeypair … -alias upload`) e montar o AAB:
   `bash gerar-aab-stable.sh <arquivo-assinatura.properties> <versão>` (usa a mesma configuração provada com a chave de teste).
4. Preencher Conteúdo do app: política de privacidade (https://cricribr.com.br/mods/privacidade-app.html — com /mods/; na raiz não existe), Data Safety (DATA-SAFETY.md), público-alvo 13+, IARC,
   serviços em primeiro plano (PERMISSOES.md, 2 vídeos), anúncios = não, acesso ao app (funciona sem login).
5. **Grupo do Google dos testadores (criado por ele em 06/12, entrada aberta):** `testadores-cricrimods@googlegroups.com`
   (https://groups.google.com/g/testadores-cricrimods). É ESSE endereço que vai na faixa **Teste fechado** (Testadores → Grupos do Google).
   A lista de membros fica só no Google: nenhum e-mail de testador entra neste repositório.

## Quem chamar (20 pessoas)

- 8 da equipe/moderação do CRICRI BR (os mais ativos, que jogam pelo celular).
- 8 da comunidade (Discord/live), de celulares DIFERENTES: pelo menos 3 Xiaomi/Redmi (HyperOS mexe em Hz e permissões), 2 Samsung,
  2 Motorola (o Moto g24 já quebrou com interop pesado), 1 com Android 8–10.
- 4 reservas.
- Todos com **13 anos ou mais** e com o Among Us da Play instalado.

## Os 14 dias

| Dia | O quê | Quem |
|---|---|---|
| 0 | Envia o AAB para Teste fechado; manda o link de inscrição (opt-in) no grupo | ele |
| 1–2 | Cada testador: instalar pela Play, passar as boas-vindas, JOGAR uma partida online no CRICRI BR, conferir selo MOD | testadores |
| 3 | Roteiro 1: Replay (assistir uma partida), Otimização (FPS), conta CRICRI BR | testadores |
| 5 | Roteiro 2: fila da live numa live de teste (janelinha por cima, vez chegando), link da fila pelo chat | ele + testadores |
| 7 | Versão 2 (correções) na faixa — a Play gosta de ver o app sendo atualizado no teste | ele/sessão |
| 7–14 | Uso normal; relatório de erro pelo botão Mandar; formulário curto (3 perguntas) no fim | testadores |
| 14+ | Conferir no Console que eram ≥ 12 inscritos os 14 dias; "Aplicar para produção" (questionário em 3 partes: como recrutou, o que aprendeu, o que mudou) | ele |

## O que medir (para responder o questionário de produção)

- Instalações que abriram o jogo com mods / total (meta ≥ 90%).
- Quedas por modelo de celular (Relatório de erro + Android vitals do Console).
- Tempo da 1ª abertura (cópia dos dados + interop gerado no aparelho, sem download no Stable).
- O que mudou entre a versão 1 e a 2.

## Atenção

- ~~Sem a libunity embutida, o Stable não carrega mod no Among Us 2026.12.1~~ Resolvido pelo caminho (a) (CAMINHO-A-LIBUNITY-DO-JOGO.md):
  os 5 mods rodam com a libunity do próprio jogo 12.1, provado no emulador e no celular dele.
- O AAB do teste só sai depois que as versões compatíveis estiverem publicadas no catálogo do site (o AAB = produção; decisão de 06/12).
- Internal app sharing (link rápido) reassina com outra chave: serve para o 1º teste, mas não instala por cima do APK do site.

## Lições das avaliações do Starlight (08/12, 260 lidas: 104 ruins) — conferir com os testers

1. **"Precisa atualizar" sem atualização na Play (60 das ruins).** No nosso Stable não há catálogo nem oferta de APK (o app nunca pede
   "atualize" por versão mínima). MAS há um caso: quando o Among Us novo não abre o BepInEx com a libunity do próprio jogo, o app mostra
   `BootstrapActivity.FALHA_SEM_PECA` ("Atualize o CriCri Mods e toque em JOGAR de novo") e para ali — mesmo que a Play ainda não tenha a
   versão nova para aquele celular. A FAZER: trocar por "A versão nova do CriCri Mods está chegando na Play" + botão "Jogar sem mods"
   (abre o Among Us normal) e, quando existir, a In-App Updates API da Play (só oferece o que a Play já liberou para o aparelho).
   Testers: anotar se algum viu "Atualize" sem ter atualização na Play.
2. **Crash ao entrar ou criar sala (25).** Roteiro dos dias 1–2: entrar numa sala do CRICRI BR, criar uma sala, sala oficial (os mods
   desligam fora do CRICRI BR). Pedir o relatório pelo botão Mandar a cada queda.
3. **Conta desconectada / login perdido depois do mod (20).** Conferir: depois de jogar com o mod, abrir o Among Us normal — a conta da
   Innersloth continua logada? A chave do CRICRI BR continua ligada depois de reiniciar o celular e de uma atualização do app pela Play?
4. **Conexão: "sem internet", "banido ao entrar" (7).** Anotar a região e a hora; conferir no servidor se foi expulsão do anfitrião
   (como a "Kicked: null" da América do Norte em 06/12) ou queda de rede.

**Quando o Among Us atualiza (hoje):** o app traz pronta só a interop do jogo 2026.12.1 (7794). Num jogo novo, o BepInEx gera a interop
no próprio celular na 1ª abertura (demora e usa ~800 MB; o app reabre o jogo sozinho no fim). Se algum mod usar algo que o jogo novo não
tem, aquele mod não carrega (os outros seguem). Se a libunity do jogo novo não abrir o BepInEx, aparece a mensagem do item 1.

5. **Não saber logar (o CriCri, 08/12 ~02h: "ja to vendo nota baixa por nao saberem logar").** Hoje, para entrar na fila, a pessoa
   precisa achar sozinha 3 coisas: Logar no CRICRI BR, ligar a Twitch na aba Conta e voltar ao Início. A FAZER na versão 2 (dia 7):
   com a fila aberta, o Início mostra SEMPRE o botão "Entrar na fila"; se faltar algo, o botão leva passo a passo ("1 de 2: entrar no
   CRICRI BR", "2 de 2: ligar a Twitch") e volta sozinho para a fila. Medir com os testers: quantos entram na fila sem ajuda.

6. **Do zero até a fila, gravado (08/12, Redmi Android 16, app do site 0.3.7): 9 min e ainda sem terminar.** Detalhe com os tempos em
   `C:\Users\chris\CriCri-Operacao-2.0\frentes\dificuldades-celular-08-12.md`. Junta com as lições 1 e 5, para a versão de lançamento:
   - **Achar a fila no jogo:** ~1 min parado em JOGAR/ONLINE; achou "LIVE CRICRI" só aos 6:20. A FAZER: o caminho da fila começa no
     app (lição 5) e, no jogo, a fila aparece logo na primeira tela.
   - **Twitch:** escolheu Google e a Twitch respondeu "Você nunca fez login com esta conta"; depois de autorizar, caiu em "Nada foi
     ligado" e precisou autorizar de novo; "É a sua conta?" confunde. A FAZER: explicar antes ("entre com a conta da Twitch em que você
     assiste à live") e mostrar na volta o que foi ligado, sem pedir a autorização duas vezes.
   - **Telas de 1ª vez repetidas** (política, ano, nome aleatório) e **o Replay vazio sem dica**. A FAZER: cada tela de 1ª vez uma só
     vez; no Replay vazio, dizer como aparece a primeira partida.
   - A janelinha (Sobrepor) foi fácil: manter.
   Medir com os testers: tempo do zero até entrar na fila, e em que passo cada um travou.

7. **"Pede microfone só pra avisar" (o CriCri, 08/12 ~02:25, exportando um replay).** Ao tocar em EXPORTAR, o Android mostra o pedido de
   MICROFONE: é o RECORD_AUDIO que o AudioPlaybackCapture exige para gravar o SOM DO JOGO (`ExportarVideo.Consentimento`; o microfone
   nunca é aberto). O jogador acha que a voz dele é gravada, e isso vira nota baixa. Hoje o pedido aparece direto, sem explicação; quem
   nega já exporta sem som (o serviço avisa "sem som" no fim). A FAZER na versão de lançamento: antes do pedido, uma tela curta do app
   dizendo "O Android chama de microfone, mas o CriCri Mods só grava o SOM DO JOGO no vídeo. Sua voz não é gravada", com os botões
   "Continuar" e "Exportar sem som" (este nem mostra o pedido do Android). Medir com os testers: quantos negam o pedido.
