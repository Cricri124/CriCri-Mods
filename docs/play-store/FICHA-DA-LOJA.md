# Ficha da loja (Google Play) — RASCUNHO

06/12/2026. Atualiza o rascunho de 07/11 (`cricriqol\docs\CRICRI-MODS-PLAY-STORE.md`) para o app de hoje. Nada enviado.

## Textos

- **Nome do app (até 30):** `CriCri Mods` (11). Sem "Among Us" no nome: marca de terceiro (política de PI/Impersonation).
- **Descrição curta (até 80):** `Abra o Among Us que você já tem com os mods do CriCri e jogue no CRICRI BR.` (76)
- **Categoria:** Ferramentas (é o que o Starlight usa; "Jogos" faria a Play tratar como jogo próprio).
- **Tags:** mods, comunidade, ferramentas para jogos.
- **Contém anúncios:** Não. **Compras no app:** Não.
- **Público-alvo:** 13–15, 16–17, 18+ (NÃO marcar menos de 13). Sem apelo infantil na ficha.
- **E-mail de contato:** [dele]. **Site:** https://cricribr.com.br. **Política de privacidade:** [endereço público, ver POLITICA-DE-PRIVACIDADE.md].

## Descrição completa (até 4.000)

> O CriCri Mods abre o Among Us que você já tem no celular com os mods do CriCri, do canal de Among Us, e leva você direto para o
> servidor brasileiro CRICRI BR.
>
> COMO FUNCIONA
> • Instale o Among Us pela Play Store.
> • Abra o CriCri Mods, escolha os mods e toque em JOGAR. O Among Us abre com os mods ligados.
> • Pelo ícone normal do Among Us, o jogo continua sem mod nenhum.
>
> O QUE VEM NO APP
> • CriCri Replay: assista às suas partidas de novo dentro do jogo, com a visão de cada jogador.
> • Servidor CRICRI BR: a região brasileira do CriCri, com servidor em São Paulo e menos atraso para quem joga do Brasil.
> • Otimização: mais FPS e opções de imagem para celulares mais fracos.
> • Conta: entre com a sua conta do jogo e acompanhe o seu nível no CRICRI BR.
> • Fila da live: quando o CriCri está ao vivo, entre na fila para jogar com ele direto pelo app.
> [conferir a lista com os mods embutidos NA VERSÃO enviada — `fusionApp/src/main/assets/mods/mods.json`]
>
> IMPORTANTE
> • Os mods vêm dentro do próprio app. Mod novo chega como atualização pela Play Store.
> • Você precisa ter o Among Us instalado pela Play Store.
> • Os mods seguem a política de mods da Innersloth: o selo MOD fica na tela durante a partida.
> • O app não tem anúncios nem compras e não lê a sua senha.
>
> Código aberto (GPL-3.0), feito a partir do Fusion Core, da All Of Us: [endereço do código da versão].
>
> Este app não é afiliado ao Among Us nem à Innersloth LLC, e o conteúdo não é endossado nem patrocinado pela Innersloth LLC. Partes do
> material são propriedade da Innersloth LLC. © Innersloth LLC.

Evitar na ficha: "oficial", logo/arte/capturas de marketing do Among Us, "sem vantagem" (alguns mods mudam a partida no servidor dele),
promessas de mod que não está no app, "baixe mods" (o Stable não baixa).

## Respostas da revisão (se perguntarem)

- O app não baixa código: os mods e o runtime (.NET, BepInEx) vêm no AAB; mudam só com atualização pela Play.
- Abre só o Among Us instalado pela Play (`<queries>` com o pacote do jogo; sem QUERY_ALL_PACKAGES); o jogo do usuário não é alterado no
  disco — roda dentro do processo do app, como o Starlight (mencionar só como referência, não como garantia).
- Base legal da modificação: Termos da Innersloth §9 + Mod Policy (selo MOD, aviso de não afiliação, sem monetização).
- Código aberto: endereço do GitHub na tela "Sobre" (`SOURCE_URL`).
- Credenciais de teste para o revisor: o app funciona sem login (conta convidada do jogo). Se pedirem, criar uma conta de TESTE do
  CRICRI BR só para a revisão (dele).

## Classificação (questionário IARC)

Responder pelo que aparece na tela, que é o Among Us: violência de desenho (eliminações), interação entre usuários (chat do jogo, salas
online), compartilhamento de informação limitado. O Starlight saiu "Livre" com "Usuários interagem"; o nosso resultado sai do
questionário — não chutar.
