# Estado da 0.3.6 — implementação concluída, build pendente (04/12/2026)

Worktree `C:\Users\chris\CriCri-Mods-fotos`, ramo `feat/fotos-dos-mods` (base v0.3.5, 938493a). **Gradle não executado, APK não compilado nesta etapa, testes Android ainda não executados. Nada commitado, enviado ou publicado.**

## O que já estava feito e foi preservado

- Os 11 cartões reais de mods em WebP, `fusionApp/src/main/res/drawable-nodpi/foto_mod_*.webp`; nenhuma arte gerada por IA.
- Fotos na lista (`item_mod.xml`) e no detalhe (`sheet_mod.xml`), com o estilo `CriCri.FotoDoMod` em `styles.xml`.
- `SelectorActivity.foto`, `chaveDaFoto` e `mostrarFoto`, com foto no lugar do ícone pequeno quando houver uma chave conhecida.
- Campo opcional `ModsManager.Mod.imagem`, apenas para selecionar uma foto embutida.
- Versão 0.3.6, `versionCode` 10; as alterações de versão já estavam no worktree.
- Campo `ModsRemotos.Catalogo.app` obtido do catálogo validado e a base `tools/AtualizacaoDoApp.java`.

## O que foi concluído nesta etapa

1. `strings.xml`: título, ATUALIZAR, Depois, Tentar de novo, progresso e explicação da permissão em português simples; erros de espaço, rede, hash e instalação, incluindo a exigência de mesma assinatura pelo Android.
2. Manifest: permissão `REQUEST_INSTALL_PACKAGES`.
3. `activity_selector.xml` e `SelectorActivity`: aviso no topo, `LinearProgressIndicator`, botões, consulta a `AtualizacaoDoApp.disponivel(this, BuildConfig.VERSION_CODE)` no `refresh()` quando não há operação em andamento, ocultação com o jogo aberto e adiamento por 24 horas. Download e cópia para o instalador fora da thread principal. Estado preservado na recriação da Activity por `ViewModel`. Permissão pelo caminho existente `podeInstalar`/`telaDaPermissao`. Receiver `ACAO_RESULTADO` não exportado, abertura de `EXTRA_INTENT` quando a tela estiver retomada e o jogo fechado, mensagens por status, limpeza do APK e nova tentativa após erro.
4. `AtualizacaoDoApp`: correção da cópia para recusar bytes extras em vez de descartá-los, cancelamento de download quando a tela é encerrada definitivamente e validação dos tipos/números do campo `app`. Downloads são serializados para não escrever o mesmo arquivo ao mesmo tempo. O formato externo permanece o mesmo.
5. `ferramentas/publicar-mods.js`: opções `--apk`, `--apk-versao` e `--apk-codigo`; cópia do APK e inclusão de `app`; preservação exata do `app` anterior quando não forem passadas. A preparação está isolada em `ferramentas/apk-do-catalogo.js` para testar sem acessar chaves ou executar o publicador. O fluxo existente de assinatura não foi alterado.
6. `docs/atualizacao-do-app.md`: formato existente, comportamento do aviso, preparo local, requisitos e caminhos para a pessoa que vai compilar e testar.
7. Testes Android adicionados: `AtualizacaoDoAppTest` cobre `ler`, `urlPermitida`, `escolher`, `adiada`, `conferir`, bytes extras, reaproveitamento de APK conferido, assinatura inválida, limpeza, permissão e mensagens de status. `AtualizacaoNaTelaTest` cobre o aviso, adiamento, jogo aberto, permissão, confirmação, erro/cancelamento/sucesso e recriação da tela em SDK 28 e 35. **Escritos, ainda não executados.**
8. `TelasFotoTest`: fotos dos cinco mods conhecidos na lista e no detalhe, seis chaves adicionais pelo catálogo, ausência/chave desconhecida mantendo o ícone e aviso em tela estreita. Compara a foto exibida com o recurso esperado, verifica proporção 16:9 e grava capturas em `fusionApp/build/telas/`. Falha ao gravar captura agora falha o teste. **Capturas ainda não geradas nesta etapa.**
9. `compilar-debug.sh` na raiz: Bash para Git Bash, wrapper `gradlew`, módulo `:fusionApp`, tarefas `assembleDebug` e `testDebugUnitTest`, sem tarefas extras. `gradlew` normalizado para LF; `.gitattributes` mantém LF nos dois scripts. O script não foi executado.

As alterações preexistentes foram mantidas. Cópias locais dos arquivos que já existiam e foram editados estão em `build/backup-0.3.6-20261204-025356/` (pasta ignorada pelo Git).

## Verificado sem compilar

- 8 testes Node de `ferramentas/apk-do-catalogo.test.js`: passaram. Incluem cópia/hash/tamanho, preservação de `app`, opções inválidas, limites, proteção de nomes existentes e código crescente.
- Sintaxe de `publicar-mods.js` e `apk-do-catalogo.js`: válida com `node --check`; o publicador não foi executado.
- Sintaxe do script Bash com `bash -n` e leitura dos XMLs alterados: válidas.
- Referências de IDs/textos do aviso conferidas; 11 WebPs existentes abertos e confirmados em 1280×720 (716162 bytes no total).
- `git diff --check`: sem erros de whitespace.

Essas verificações não comprovam compilação Java, execução do Robolectric nem instalação real.

## O que ficou de fora / próxima execução

- Outra pessoa deve executar **`bash compilar-debug.sh`**, conferir os testes Gradle, abrir o APK debug e revisar as capturas. Não foi localizado `pesado.sh` neste checkout; o script pedido nesta etapa é o comando de build documentado.
- Medir o APK debug gerado contra a 0.3.5 e verificar o impacto das fotos: pendente, porque não houve build.
- Validar em Android real: permissão liberada/negada, confirmação/cancelamento do instalador, falhas de espaço/rede/arquivo/instalação, fechamento do app e retorno após atualizar. Também falta testar a troca de versão com assinaturas compatíveis em um ambiente de teste preparado pela pessoa responsável.
- Nenhuma chave, arquivo de assinatura, `*.dpapi`, keystore ou `signingConfigs` foi alterado. Nenhuma compilação release ou publicação foi feita. Não foram executados `git commit` nem `git push`.
- O item antigo de compilar pelo `pesado.sh`, medir e commitar foi substituído pela instrução atual: entregar o script e deixar a execução para outra pessoa; commit e publicação estão proibidos nesta etapa.

As seis fotos sem mod próprio no app (`primeira-pessoa`, `mundo-invertido`, `retro`, `voz`, `espectro`, `roleta`) continuam aparecendo somente se o catálogo indicar `"imagem": "<chave>"`.
