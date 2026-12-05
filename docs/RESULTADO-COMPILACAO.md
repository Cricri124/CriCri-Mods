# Resultado da compilação do rework

05/12/2026 · `C:\Users\chris\CriCri-Mods-rework` · ramo `feat/rework-design`.

**Etapa não concluída. Na volta 1, a compilação externa do coordenador chegou aos testes e falhou em `ReworkCapturasTest` por `FingerprintManager` ausente. A correção está escrita e aguarda nova execução pelo coordenador. Não há APK novo nem aprovação dos testes e das capturas atuais.**

## Comando e resultado real

Na retomada anterior à volta 1, as três tentativas foram feitas no Git Bash, a partir da raiz deste worktree, com este comando exato:

```bash
bash "C:/Users/chris/AppData/Local/Temp/claude/d2ed835ae2f362f9/e81021b9-1f7f-4204-a6a8-c4ff0489dfaf/scratchpad/ultra/pesado.sh" rework-app bash compilar-debug.sh
```

Todas terminaram com código 1 em `:fusionApp:compileDebugJavaWithJavac`. Nenhuma retornou 75. Não foi executado Gradle fora desse comando.

Log da última tentativa: [compilacao-bloqueada-2026-12-05.log](validacao-rework/compilacao-bloqueada-2026-12-05.log). O script agora também guarda o log de cada execução em `fusionApp/build/compilacao-debug.log`, mantendo `pipefail`, as duas tarefas e a interrupção em caso de erro.

## O que quebrou e o que foi feito

| Problema | Evidência e tratamento | Situação |
| --- | --- | --- |
| `FusionConfig` não encontrado pelo javac; acesso negado ao `R.jar` | Os `.class` Kotlin e o JAR existem e são legíveis. A resolução de caminhos do Java (`Path.toRealPath`) falha com `AccessDeniedException`, inclusive no próprio diretório do worktree. O fechamento do ZipFileSystem aparece na causa do erro do Gradle. | Bloqueio do ambiente, não corrigido. Código do motor preservado. |
| Possível estado incremental antigo | A pasta `fusionApp/build/tmp/compileDebugJavaWithJavac` foi guardada em `docs/validacao-rework/javac-incremental-anterior`; a tentativa seguinte falhou da mesma forma. | Regenerar o estado incremental não resolveu. Nada foi apagado. |
| Duas falhas antigas em `TelasFotoTest` | A conta fictícia era um arquivo inválido de um byte. A leitura em segundo plano podia removê-lo, fazendo a conta aparecer desligada e `chave_br_mais` ficar sem altura. `ContaVisualDeTeste` agora usa armazenamento cifrado de teste e respostas locais de fila/Twitch, sem rede. | Correção escrita, ainda sem execução. Mantidas as verificações de vínculo, menu, exclusão da conta fictícia e alvos de 48dp. |
| Faltavam capturas de Nível e das outras abas com fonte grande | Adicionado `ReworkCapturasTest`: três configurações, espera pelas fotos originais, conteúdo rolável, verificações de texto e barra JOGAR. Os números da conta são fixtures identificadas como teste. | Três testes preparados, ainda não compilados. |
| Documento dizia opção 02 | Atualizado para a opção 01 escolhida em 05/12. Conferido o adaptive atual. | Apenas documentação; imagens e ícones mantidos. |

O diagnóstico mínimo está em [DiagnosticoCaminhos.java](validacao-rework/DiagnosticoCaminhos.java). Ele somente consulta caminhos. Não foram alteradas permissões. Foi solicitada ao usuário a execução do comando no Git Bash fora da sandbox para obter o próximo resultado.

## Testes

| Origem | Total | Passaram | Falharam | Pulados |
| --- | ---: | ---: | ---: | ---: |
| Relatórios antigos encontrados, de 04/12, antes destas correções | 170 | 167 | 2 | 1 |
| Executados nesta rodada de 05/12 | 0 | 0 | 0 | 0 |

**Zero falhas nesta rodada não significa aprovação: a compilação impediu a execução de toda a suíte.** Os três testes de capturas novos também não executaram.

O teste anteriormente pulado foi `InteropProntoPacoteRealTest.oPacoteDoSiteViraOInteropDoCelular`, por faltar `INTEROP_PACOTE`. Não foi desligado nem modificado. Existe a pasta candidata `C:\Users\chris\Downloads\CriCri-Mods-interop-2026.11.3`, com manifesto e ZIP, consultada apenas para identificar o pré-requisito. A compatibilidade desse pacote ainda precisa ser testada. Para afirmar que todos passaram, esse teste também precisa executar com o caminho na variável de ambiente.

`git diff --check` passou após as edições de código desta rodada. Não substitui compilação nem testes.

## APK debug

Não foi encontrado APK em `fusionApp/build/outputs/apk/debug/` nem gerado um novo nesta rodada.

| Medida | Resultado |
| --- | --- |
| Referência informada da 0.3.6 | 52.454.044 bytes |
| APK debug do rework | Não gerado |
| Diferença em bytes e porcentagem | Não calculável sem o APK |

## Capturas e comparação

As imagens existentes foram preservadas em [antes-compilacao-2026-12-05](validacao-rework/antes-compilacao-2026-12-05/). São o **antes desta rodada**, já com parte do rework, e não uma reprodução comprovada do design publicado na 0.3.6. Ainda mostram o visor recortado; não representam o ícone 01 atual.

Foram abertas estas nove imagens antigas: `home-fonte-grande.png`, `home-mods.png`, `home-tudo-ligado.png`, `aviso-atualizacao-estreita.png`, `detalhes-replay.png`, `celular-pequeno.png`, `dialogo-como-entrar.png`, `dialogo-sobre.png` e `dialogo-entrar-antes-de-jogar.png`. Os textos e ações nos trechos visíveis são legíveis. A conta supostamente ligada aparece desconectada, de acordo com a falha do teste. A folha é rolável e a captura antiga não mostra seu fim. Isso não aprova o layout atual nem os demais estados.

**Nenhum par antes/depois final está validado.** Pares a conferir após uma execução bem-sucedida; a coluna depois está pendente:

| Tela | Antes preservado | Depois esperado em `fusionApp/build/telas/` |
| --- | --- | --- |
| Início em 320dp | `celular-pequeno.png` | Mesmo nome; adicional `rework-inicio-320dp.png` |
| Mods | `home-mods.png` | Mesmo nome; adicionais `rework-mods-360dp.png` e `rework-mods-360dp-conteudo.png` |
| Conta ligada | `home-tudo-ligado.png` | Mesmo nome, com preparação corrigida |
| Conta sem vínculo | `home-convidado.png` | Mesmo nome; adicionais `rework-conta-360dp.png` e conteúdo |
| Nível da conta | Não havia captura | `rework-nivel-conta-360dp.png`, conteúdo completo, dados ausentes e sem conta |
| Folha do mod | `detalhes-replay.png` | Mesmo nome; adicionais `rework-folha-mod-360dp.png` e conteúdo completo |
| Diálogo de login | `dialogo-como-entrar.png` | Mesmo nome; adicional `rework-dialogo-login-320dp-fonte-150.png` |
| Outros diálogos | `dialogo-sobre.png`, `dialogo-entrar-antes-de-jogar.png` | Mesmos nomes; adicional `rework-dialogo-live-320dp-fonte-150.png` |
| Atualização em 320dp | `aviso-atualizacao-estreita.png` | Mesmo nome |
| Fonte grande | `home-fonte-grande.png` (130%) | Mesmo nome; adicionais de cada tela com sufixo `320dp-fonte-150` (150%, não equivalentes à captura anterior) |

As imagens novas precisam ser abertas após a geração. Até lá não há revisão visual de Nível, 320dp com fonte a 150%, conteúdo completo da folha ou demais capturas novas.

## Para concluir

1. Executar num ambiente em que o Java consiga resolver os caminhos do worktree, sem alterar o motor para contornar essa falha.
2. Informar `INTEROP_PACOTE` e executar o comando exato acima.
3. Corrigir as falhas reais de compilação, teste e layout. Nenhum teste deve ser apagado ou desativado.
4. Abrir e revisar as capturas novas; repetir o comando se houver correção.
5. Registrar os números atuais, o tamanho do APK e os pares efetivamente conferidos.

Sem commit, push, tag, reset, clean, rebase ou stash. Sem alteração em versão, assinatura, chaves reais, servidor, instalação do Among Us, arte original ou processos do Roblox.

- **Volta 1 — 05/12/2026:** o log externo `.compilar-claude.log` registra falha em `:fusionApp:compileDebugUnitTestJavaWithJavac` ao resolver as sobrecargas de `Shadows.shadowOf`, que referenciam `android.hardware.fingerprint.FingerprintManager`; trocado por `Shadow.extract` com `ShadowPackageManager` em `ReworkCapturasTest`, mantendo a instalação fictícia do jogo, os três testes, as capturas e todas as asserções; removido também o import não usado de `Shadows` em `AtualizacaoNaTelaTest`. Revisados os fontes em busca de chamadas semelhantes. Nenhum teste apagado ou desligado. Nenhum Gradle, Java ou `compilar-debug.sh` executado nesta volta pelo agente; testes executados: 0 (0 passaram, 0 falharam; suíte não executada), sem APK ou capturas novos. Validação da correção pendente da próxima compilação externa pelo coordenador.
