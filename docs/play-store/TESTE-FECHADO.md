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
