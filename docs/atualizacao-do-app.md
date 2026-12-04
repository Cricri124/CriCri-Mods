# Atualização do CriCri Mods pelo próprio app

A partir da 0.3.6, a tela inicial usa o campo opcional `app` do mesmo catálogo de mods que o app já consulta: `https://cricribr.com.br/mods/catalogo.json`, com `catalogo.json.sig`. Não há API, rota ou consulta nova. O catálogo precisa passar pela validação existente antes de oferecer uma atualização. Versões anteriores à 0.3.6 ignoram esse campo; a primeira instalação da 0.3.6 nelas continua manual.

## Formato

Exemplo de uma próxima versão, dentro da raiz do catálogo (os demais campos continuam como estão):

```json
"app": {
  "versionCode": 11,
  "versao": "0.3.7",
  "url": "https://cricribr.com.br/mods/CriCri-Mods-0.3.7.apk",
  "sha256": "<64 caracteres hexadecimais do SHA-256 do APK>",
  "tamanho": 123456789
}
```

O hash e o tamanho acima são ilustrativos. A ferramenta calcula os valores reais, em bytes, a partir do arquivo informado.

- `versionCode`: número inteiro positivo, maior que o instalado para mostrar o aviso.
- `versao`: texto não vazio, com até 20 caracteres depois de remover espaços nas pontas.
- `url`: HTTPS no host exato `cricribr.com.br`, caminho terminado em `.apk`, até 300 caracteres; sem usuário, consulta, fragmento ou `..`. Só a porta padrão ou 443. O download não segue redirecionamentos.
- `sha256`: texto com 64 dígitos hexadecimais; o app aceita letras maiúsculas ou minúsculas.
- `tamanho`: número inteiro entre 1 e 419430400 bytes (400 MiB).

Sem `app`, com um campo inválido, com assinatura inválida ou com código igual/menor que o instalado, não há oferta. O campo `imagem` dos mods continua sendo apenas uma chave de foto embutida, sem download de imagens.

## O que aparece no app

O aviso no topo mostra “Atualização disponível: …”, ATUALIZAR e Depois. Fica escondido enquanto `GameRuntime.jogoAberto()` for verdadeiro. Depois adia somente aquela versão por 24 horas; outra versão pode aparecer antes disso.

Se faltar a permissão para instalar apps desconhecidos, uma frase explica o motivo e abre a configuração do Android para o CriCri Mods. Ao voltar com a permissão liberada, o fluxo continua. Se a pessoa não liberar, pode tentar pelo botão novamente.

O download e a cópia para o `PackageInstaller` rodam fora da thread principal. O progresso aparece no aviso; os botões ficam desabilitados durante a operação. Um `ViewModel` mantém o estado se a Activity for recriada. A confirmação só abre com a tela retomada e o jogo fechado.

O APK só vai para o instalador depois de conferir tamanho e SHA-256. Bytes extras também são recusados, mesmo se o começo do arquivo tiver o hash esperado. O receiver de `ACAO_RESULTADO` usa `RECEIVER_NOT_EXPORTED`: `STATUS_PENDING_USER_ACTION` abre `Intent.EXTRA_INTENT`; falhas usam `mensagemDoStatus`, apagam o APK e permitem nova tentativa. Cancelamento libera os botões; sucesso limpa o arquivo e o aviso. Ao executar a versão nova, a consulta também limpa o APK antigo do cache.

As mensagens distinguem falta de espaço, falha de download, arquivo que não confere e falha de instalação. O Android exige a mesma assinatura do app instalado; o aviso de erro de instalação explica isso. Um APK debug não substitui uma instalação com assinatura diferente.

## Preparação local do catálogo

O comando abaixo é um exemplo para uso posterior; não foi executado nesta entrega:

```bash
node ferramentas/publicar-mods.js --apk "caminho/CriCri-Mods-0.3.6.apk" --apk-versao 0.3.6 --apk-codigo 10
```

As três opções são usadas juntas. Informe a versão e o `versionCode` reais do APK: a ferramenta não extrai esses valores do manifest do binário. A versão deve ter o formato `0.3.x` e o código deve caber em um inteiro positivo do Android.

A ferramenta copia o arquivo como `CriCri-Mods-<versao>.apk` na mesma pasta de saída já usada para os mods e inclui os cinco campos de `app` no catálogo. O fluxo existente de assinatura do catálogo permanece igual. Um arquivo de mesmo nome com conteúdo diferente é recusado; um APK diferente exige código maior. Arquivos de versões anteriores permanecem na pasta.

Sem opções de APK, o `app` do `catalogo.json` anterior da pasta de saída é preservado exatamente. Se não houver esse campo, continua ausente. Por isso, use a pasta que contém o catálogo anterior ao preparar uma atualização só dos mods. Nenhum comando daqui envia arquivos ao site automaticamente.

## Compilação e testes para quem vai executar

Na raiz, pelo Git Bash do Windows:

```bash
bash compilar-debug.sh
```

O script usa `gradlew` da raiz e o módulo confirmado em `settings.gradle.kts`:

```text
:fusionApp:assembleDebug :fusionApp:testDebugUnitTest
```

Prepare o JDK e o Android SDK exigidos pelo projeto; o daemon do Gradle está configurado para Java 21. O script não altera essa configuração, não recebe tarefas extras e para com código de erro se o Gradle falhar. `gradlew` e `compilar-debug.sh` usam LF, com regras em `.gitattributes` para manter isso no Windows.

Saídas esperadas após uma execução bem-sucedida:

- APK debug em `fusionApp/build/outputs/apk/debug/`.
- Relatório de unidade em `fusionApp/build/reports/tests/testDebugUnitTest/index.html`.
- Capturas do Robolectric em `fusionApp/build/telas/`, incluindo fotos na lista e no detalhe e o aviso em tela estreita.

Os testes do preparo do APK podem ser executados separadamente com `node --test ferramentas/apk-do-catalogo.test.js`. Usam arquivos falsos em `build/testes-apk-catalogo/`, sem acessar chaves, assinar ou publicar. Os testes Android usam o `CatalogoDeTeste` existente, com material descartável criado em memória durante o teste.

Nesta entrega, só as verificações estáticas e os testes isolados em Node foram executados. Compilação Android, testes Gradle/Robolectric, inspeção das capturas, medição contra a 0.3.5 e instalação em celular continuam para a pessoa responsável por rodar a build.
