# Ícone do CriCri

As três opções têm 512×512 e usam a mesma arte, guardada sem alteração em `arte-original.png` (SHA-256 em `verificacao.json`). Não houve geração por IA, redesenho do visor ou imagem externa.

1. `01-arte-inteira.png`: enquadramento original, com o fundo desenhado pelo CriCri.
2. **`02-visor-nave.png` — aplicada:** visor recortado sobre o fundo sólido do app. A borda escura separa o visor do fundo; o desenho fica legível pequeno.
3. `03-visor-verde.png`: mesmo recorte sobre verde sólido, lembrando a cor da arte original.

`aplicado-redondo.png` e `aplicado-quadrado.png` simulam as máscaras do launcher. O adaptive tem camada de 432×432 (108dp em xxxhdpi), com a diagonal da arte dentro do círculo seguro de 66dp. O fundo é uma cor XML. `android-13-monocromatico.png` é a prévia do contorno e do risco extraídos dos pixels escuros do visor: o Android escolhe a cor final.

Android 7 usa PNGs de 48/72/96/144/192px por densidade. Android 8+ usa fundo + primeiro plano; Android 13+ recebe também o monocromático. A arte grande fica fora dos recursos do APK.

Para reproduzir, com Pillow instalado: `python ferramentas/gerar-icones.py`, da raiz do projeto. O script não usa Gradle nem rede. As prévias são recortes de imagem; ainda é preciso conferir a máscara no launcher de um celular após a compilação.
