# Rework do CriCri Mods

Escopo: launcher Android em `fusionApp`, Java e XML. Revisão em 05/12/2026. O dono é o CriCri, do canal e do CRICRI BR. Nenhuma versão, assinatura, DLL ou servidor faz parte desta mudança. A partir da volta 1, a compilação fica com o coordenador, fora da caixa do agente, pelo comando com `pesado.sh` registrado em [RESULTADO-COMPILACAO.md](RESULTADO-COMPILACAO.md); o agente apenas lê e edita, sem executar Gradle, Java ou `compilar-debug.sh`.

## Revisão das telas

Foram revisados os layouts, activities, janelas criadas em Java, strings (inclusive os dois fallbacks chineses), cores, estilos por versão do Android, drawables, ícones e Manifest. Não há fragments próprios. `StubActivity` e `SecondaryStubActivity` hospedam o jogo: o tema Unity e o carregamento do jogo precisam continuar funcionando.

| Tela / janela | Problema encontrado | Aplicação do rework |
| --- | --- | --- |
| Início (`activity_selector`) | Conta, Twitch e fotos de todos os mods empurram o conteúdo; lista reconstruída e imagens abertas a cada retorno | Início, Mods e Conta em acessos fixos; JOGAR sempre à mão; mods carregados ao abrir sua aba |
| Atualização | Bloco com cores próprias e ações muito altas | Aviso plano, progresso e erro legíveis; manter ATUALIZAR, Depois, permissão e instalação do Android |
| Live / fila | Gradiente roxo, borda vermelha, selo gritando e dois botões apertados | Fundo sólido, estado em frase curta, entrar/assistir em linhas completas |
| Login do Among Us | Misturado à ligação do CRICRI BR; status compete com ação | Seção Conta com rótulo explícito do jogo, nome, validade e menu preservados |
| Conta CRICRI BR | Ligação manual escondida atrás de explicações | Conectar e Nível da conta visíveis; manter colar, ajuda, reabrir site e desligar |
| Twitch | Outra paleta e estado desabilitado com pouco contraste | Mesmos componentes; explicar o requisito; manter ligar/desligar e retorno do navegador |
| Mods (`item_mod`) | Fotos 1280×720 decodificadas para toda a lista no início; indentação sobrando sem ícone | Lista sob demanda, fotos amostradas fora da UI, busca local e estado sem resultado |
| Detalhes (`sheet_mod`) | Foto antes da ação, bloco de novidades dentro de outra superfície | Nome e chave primeiro; foto inteira, novidades como seção simples e botão Fechar |
| Como entrar / pegar a chave | Ilustrações sem limite de tamanho, espaçamentos diferentes | Conteúdo rolável, imagens contidas e texto curto; todos os passos permanecem |
| Guia de primeira abertura | Painel com elevação e medidas próprias | Mesmo fundo/tipo/botões; aponta para Conta e JOGAR; pular e voltar preservados |
| ContaActivity / EntradaRapidaActivity | Dependem do tema, não têm layout próprio | Diálogos compartilham tokens; login recebido, erro, renovar e jogar convidado mantidos |
| Preparação (`activity_bootstrap`) | Espera sem identidade; erro usa outro tipo de diálogo; toasts em inglês | Arte existente pequena, progresso acessível, texto PT-BR e diálogo Material comum |
| Espera sobre Unity (`loading_view`) | Container desnecessário e texto contornado de 20sp | Coluna simples, fundo sólido translúcido, texto legível e spinner menor |
| Ajustes avançados (`activity_game_settings`) | Tema genérico, textos em inglês, cards e wrappers demais | Lista plana e tema comum; manter escolha de Activity e switches existentes |
| Item de jogo legado / dropdown | Wrapper e cartão redundantes; área do dropdown pequena | Linha simples, toque mínimo de 48dp; recurso legado continua disponível |
| Sobre / licenças | Texto legal pequeno e aparência sem padrão | Mesmo diálogo e texto selecionável de 14sp; avisos legais completos |
| Atalho / Xiaomi / relatório / metadados | Várias janelas, todas com ações indispensáveis | Tema comum; textos e ações existentes mantidos, sem etapas novas |
| Bolha da fila | Vermelho, ciano e verde próprios, frases em caixa alta | Tokens do app, posição legível, toque/arraste e abertura na vez preservados |
| Avisos de live / exportação de vídeo | Superfícies desenhadas pelo Android | Preservar canais, progresso, permissões, intents e ações; ícone simples e cor comum |
| Ícone / splash | PNG grande em mdpi; adaptive sem monocromático | Derivar variantes da arte atual, aplicar área segura e recurso Android 13 |

`PROCURAR` pertence ao mod Unity (`embutidos/CriCriServidor/src/ProcurarCricriBr.cs`, `/api/mod/salas`), não a uma janela Java do launcher. Seu código e as DLLs permanecem intactos. A busca de **mods** no launcher é local e não substitui PROCURAR.

## Sistema de design

- Base de nave: fundo `#101820`, superfície `#19252F`, linha `#354651`. Sem textura ou gradiente decorativo.
- Identidade: laranja `#FF8652`, texto sobre laranja `#19140F`; visor azul `#8EDDE5` para links e seleção. Texto principal `#F4F7F8`, secundário `#B8C7CE`.
- Sucesso `#8BD4AA`, atenção `#F4CD78`, erro `#FFAAA5`. Estado também tem texto; cor sozinha não explica nada.
- Roboto do sistema: título 24sp/forte, seção 18sp/forte, corpo 16sp, apoio 14sp. Sem fonte baixada; sem tracking ou eyebrow em caixa alta.
- Escala 4/8/12/16/24/32dp. Margem horizontal 20dp. Botão/toque no mínimo 48dp; JOGAR 56dp. Alturas de texto flexíveis para fonte grande.
- Cantos de 12dp, contorno de 1dp, elevação zero. Separadores e espaço no lugar de cartões dentro de cartões.
- JOGAR é a ação principal persistente. Botão secundário tem contorno; links e menus têm foco, ripple e descrição. Ícones vetoriais existentes, sem emoji.
- Diálogo: título direto, motivo curto e ação clara; corpo rolável. Folha do mod tem Fechar além de voltar/arrastar.
- Sem internet: dizer que não conectou e oferecer nova tentativa; nunca converter erro em XP zero ou fila vazia.
- Carregando: indicador só enquanto houver trabalho. Dados antigos só aparecem com aviso. Vazio: explicar o dado ausente sem números de exemplo.
- Erro de autorização: manter a chave, orientar conferir a conta. 404: recurso indisponível nesta versão do servidor. A consulta de Nível da conta respeita Retry-After e não faz polling da tela fechada.

## Navegação

Início abre pronto para JOGAR. Mods e Conta ficam a um toque, sem passar por menus. Nível da conta tem acesso direto no Início e na Conta. A aba Mods tem busca por nome/descrição e a chave ao lado de cada mod; toque na linha abre os detalhes. O botão do jogo permanece nas três abas.

Fluxos preservados: instalar o jogo; login Google opcional; renovar, compartilhar ou colar login; conexão CRICRI BR no lobby/site/chave; Twitch; fila da live com retomada depois do login; assistir; mods ligados/desligados/sempre ligados; fotos e novidades; Oficina em breve; atualização; atalho; guias; relatório voluntário; licenças; permissões e arquivos solicitados pelo motor.

## Telas novas

1. **Nível da conta**: nick, nível, XP e avanço calculado apenas com os limites enviados; ranking geral e **Ranking do mês**, números de partidas, raros, sorteio e campos de perfil que vierem. Fila é uma consulta independente: sua falha não esconde o nível.
2. **Mods** como destino próprio na navegação, com busca local e vazio explícito.
3. **Conta** como destino próprio, reunindo os três vínculos já existentes.

`GET /api/mod/conta` vem do contrato e de `SiteDaApiDoModConta.cs`. `ranking.daSemana` recebe `s.PosicaoDoMes`; a interface escreve **Ranking do mês** e não renomeia o campo de rede. A fila usa apenas campos já lidos por `BolhaDaFila`: `estado`, `nick`, `posicao`, `total`, `chance`, `pontos`. Divergências e ausências estão em [NIVEL-DADOS-QUE-FALTAM.md](NIVEL-DADOS-QUE-FALTAM.md).

## Desempenho e verificação

Reduzir a árvore de layouts, manter uma leitura do catálogo por refresh, não inflar as linhas dos mods antes de abrir a aba, decodificar fotos fora da UI com amostragem e cache limitado. Nível só consulta ao abrir ou tentar novamente, com cache em memória por conta, intervalo e ETag. Nenhum dado privado vai para disco novo ou logs.

Revisar os testes existentes de conta, atualização, fotos, novidades e abertura. Ajustar a navegação dos testes e adicionar testes JVM do contrato, progresso, ausências e respostas HTTP. `compilar-debug.sh` usa o wrapper da raiz e o módulo `:fusionApp`, testes JVM e APK debug, e agora guarda o log em `fusionApp/build/compilacao-debug.log`. O comando externo com a trava de RAM continua obrigatório.

## Estado

**Feito no código:** os 10 layouts anteriores foram repaginados e o 11º é a tela Nível da conta. Tema único aplicado às activities nativas, diálogos, folha do mod, guia, preparação, espera sobre o jogo, bolha, notificações e barra do navegador de login. Início/Mods/Conta têm navegação fixa; JOGAR e a instalação permanecem na barra inferior. Nível da conta usa apenas os contratos já encontrados; a resposta parcial da fila tem tratamento independente.

As fotos originais dos mods foram preservadas. A lista só é criada quando Mods abre; fotos de lista usam até 640px, detalhes até 1280px, decodificação em segundo plano e cache de 8 MiB. O catálogo é reaproveitado no refresh, no resumo e na checagem de compatibilidade. Ajustes passaram de 31 nós/profundidade 9 para 17/profundidade 5; a estrutura inicial passou de profundidade 8 para 7. O início ganhou controles, mas deixou de criar as linhas e decodificar todas as fotos na abertura. Não foi medido tempo de inicialização em aparelho.

Ícone escolhido pelo CriCri em 05/12: **opção 01, arte inteira verde**. Os adaptive v26/v33 usam `icone_cricri_arte` como fundo e frente transparente; as densidades legadas e o splash mantêm a arte inteira. A referência anterior à opção 02 estava desatualizada. Nenhum recurso de imagem foi modificado nesta retomada.

**Verificado sem compilar:** XML bem formado; referências locais de recursos e IDs; ausência de gradientes XML; estilos pai conferidos no AAR Material 1.14.0 já instalado; PNGs abertos e dimensões verificadas; `git diff --check`; sintaxe bash de `compilar-debug.sh`. O relatório reproduzível é [VERIFICACAO-DESIGN.json](VERIFICACAO-DESIGN.json), gerado por `python ferramentas/verificar-design.py`. Isso não substitui AAPT, javac ou execução do app.

**Primeira retomada em 05/12 — histórico do bloqueio local:** o comando solicitado foi executado três vezes no Git Bash, dentro deste worktree e através da trava de RAM. Todas as tentativas pararam em `:fusionApp:compileDebugJavaWithJavac`. O Java consegue ler os arquivos, mas `Path.toRealPath()` recebe `AccessDeniedException` nos caminhos do worktree; isso também ocorre com `R.jar` e com a pasta das classes Kotlin, produzindo mensagens de `FusionConfig` não encontrado. Não houve execução de testes nem geração de APK nesta rodada. O diagnóstico e o log estão em [RESULTADO-COMPILACAO.md](RESULTADO-COMPILACAO.md).

**Volta 1 em 05/12 — correção aguardando compilação externa:** o coordenador avançou até `:fusionApp:compileDebugUnitTestJavaWithJavac`, que falhou por `FingerprintManager` ausente na resolução de `Shadows.shadowOf`. `ReworkCapturasTest` agora usa `Shadow.extract` com `ShadowPackageManager`, como os outros testes do projeto; o import não usado de `Shadows` em `AtualizacaoNaTelaTest` também foi removido. Mantidos a preparação do jogo fictício, os três testes de capturas e todas as verificações. O agente não executou Gradle, Java nem o script nesta volta. Ainda não há resultado dos testes, APK ou capturas novos; a confirmação depende da próxima execução pelo coordenador.

**Resultados anteriores encontrados, sem confundir com esta rodada:** havia 25 relatórios XML datados de 04/12, somando 170 testes: 167 passaram, 2 falharam e 1 foi pulado por faltar `INTEROP_PACOTE`. As duas falhas eram de `TelasFotoTest`. A preparação da conta fictícia foi corrigida: o arquivo inválido de um byte foi substituído pelo armazenamento cifrado de teste; as consultas externas de fila/Twitch recebem respostas locais. As mesmas verificações de interface continuam. Essa correção ainda não foi executada.

**Capturas:** as imagens antigas foram preservadas e nove foram abertas para revisão. Elas já mostram parte do rework, mas ainda têm o ícone anterior, portanto não comprovam o estado atual. `ReworkCapturasTest` foi preparado para gerar Início, Mods, Conta, Nível, folha do mod e diálogos em 360dp, 320dp e 320dp com fonte a 150%, incluindo o conteúdo rolável e verificações de corte de texto. Esses três testes novos ainda não compilaram nem geraram imagens. Não há antes/depois final aprovado.

**Pendente para concluir esta etapa:** executar o comando com `pesado.sh` num ambiente em que o Java consiga resolver os caminhos; corrigir as falhas que aparecerem; fornecer `INTEROP_PACOTE` para não pular o teste do pacote real; conferir as novas capturas; medir o APK debug e comparar com 52.454.044 bytes. TalkBack, launcher Android 8/13, abertura real do jogo e retornos externos continuam sem validação em aparelho. Não houve consulta autenticada ao servidor.

**Limites de escopo:** o PROCURAR e as outras janelas Unity continuam no mod, com código e DLLs intactos. Páginas Google/Innersloth/Twitch, seletor de arquivos, permissões, instalador e compartilhamento são interfaces externas. O tema Unity e as strings internas de janela livre foram preservados. Mono já não é fornecido neste app e a biblioteca alternativa já depende de `ALLOW_RUNTIME_DOWNLOADS`; os switches agora explicam e desabilitam as opções indisponíveis, sem alterar o motor. Dados faltantes e a diferença entre a cópia local do servidor e o cliente estão no documento de dados. Nenhuma API, rota ou campo de servidor foi criada.

Chaves e assinatura, arquivos Gradle de versão e configuração, `versionCode`/`versionName` e servidor não foram modificados. Sem commit, push ou publicação.
