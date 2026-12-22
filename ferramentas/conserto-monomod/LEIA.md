# MonoMod.Core.dll com um método corrigido (22/12/2026)

> **SITE: publicar e assinar `interop-7794-5af623fb.json` ANTES do APK do site.** Sem ele, o celular gera o interop sozinho (2 a 3 GB de
> memória). Só com o "pode" do CriCri. O AAB da Play leva o interop dentro, nunca consulta o site e não depende disso.
>
> **Não suba o manifesto de `src/interopEmbutido`.** Ele aponta para `interop-7794-5b235324.zip`, que só existe dentro do app (no site dá 404).
> O do site é uma cópia do `interop-7794-cde9352c.json` publicado, trocando só o campo `bepinex`: continua apontando para o
> `interop-7794-9bc3ceae.zip`, que já está no ar. Não apague nem mude os arquivos antigos: quem não atualizou ainda usa.

O MonoMod.Core.dll do `BepInEx-arm64.zip` fechava o mesmo descritor de arquivo duas vezes em `PosixNativeLibraryDrop.DropLibrary`
(o `FileStream` fecha e o `finally` chamava `close` de novo). O segundo `close` podia fechar um arquivo de outra parte do app e derrubar o
jogo na abertura. O MonoMod oficial já corrigiu o mesmo método (lá o `FileStream` não é dono e só o `finally` fecha).

| Arquivo | sha256 |
|---|---|
| MonoMod.Core.dll original | 3235e775af7c2c60364338463b5cbeeeb2f3aeba0c56a681c5e52ad393054524 |
| MonoMod.Core.dll corrigido (8 bytes) | e6fd2441e14bb746ac42e32d05c7e8d6bf77b184cf5766647796782da586dcca |
| BepInEx-arm64.zip original | cde9352c7fa85b9f27c2682a3d1ea6e2a5bfbd8fee837c01387c4b61ddd9d3e0 |
| BepInEx-arm64.zip corrigido | 5af623fb4bfcda4e1e80b382cfac405f7d787578c08a47777a8a212d10ff8574 |

    py -P corrige_monomod.py MonoMod.Core.original.dll MonoMod.Core.dll
    py -P troca_no_zip.py BepInEx-arm64.original.zip core/MonoMod.Core.dll MonoMod.Core.dll BepInEx-arm64.zip

O manifesto do interop leva o sha256 do zip: o de dentro do app virou `interop-7794-5af623fb.json` (o zip do interop de dentro do app é o mesmo).

Ao trocar a versão do BepInEx/MonoMod, confira se a DLL nova já traz `new FileStream(fd, FileAccess.Write, false)`. Se trouxer, este conserto sai.
MonoMod é MIT (github.com/MonoMod/MonoMod); a licença e o crédito continuam em `assets/legal/TERCEIROS.txt`.
