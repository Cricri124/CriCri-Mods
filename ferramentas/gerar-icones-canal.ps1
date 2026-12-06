# CriCri Mods (06/12/2026): icones dos canais BETA e TESTE (dev) a partir da arte do CriCri que ja esta no app.
# So acrescenta uma etiqueta desenhada por codigo (texto + retangulo arredondado) por cima da arte: nada de IA, nada externo.
# O canal stable (Play) usa a arte sem etiqueta (src/main).
# Uso (da raiz do projeto):  powershell -ExecutionPolicy Bypass -File ferramentas\gerar-icones-canal.ps1
# Arquivo so com ASCII de proposito (o PowerShell 5.1 le UTF-8 sem BOM como ANSI).
$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.Drawing
$raiz = Split-Path -Parent $PSScriptRoot
$res = Join-Path $raiz 'fusionApp\src\main\res'

function Desenhar-Etiqueta([string]$origem, [string]$destino, [string]$texto, [System.Drawing.Color]$cor, [double]$centroY, [double]$larguraRel) {
    $img = [System.Drawing.Image]::FromFile($origem)
    $bmp = New-Object System.Drawing.Bitmap $img.Width, $img.Height, ([System.Drawing.Imaging.PixelFormat]::Format32bppArgb)
    $g = [System.Drawing.Graphics]::FromImage($bmp)
    $g.SmoothingMode = 'AntiAlias'; $g.TextRenderingHint = 'AntiAliasGridFit'; $g.InterpolationMode = 'HighQualityBicubic'
    $g.DrawImage($img, 0, 0, $img.Width, $img.Height)
    $img.Dispose()
    $w = $bmp.Width * $larguraRel; $h = $bmp.Height * 0.105
    $x = ($bmp.Width - $w) / 2; $y = $bmp.Height * $centroY - $h / 2
    $r = $h / 2
    $p = New-Object System.Drawing.Drawing2D.GraphicsPath
    $p.AddArc($x, $y, 2 * $r, 2 * $r, 90, 180)
    $p.AddArc($x + $w - 2 * $r, $y, 2 * $r, 2 * $r, 270, 180)
    $p.CloseFigure()
    # contorno escuro (o mesmo #101820 do fundo do app) para a etiqueta separar da arte em qualquer launcher
    $borda = New-Object System.Drawing.Pen ([System.Drawing.Color]::FromArgb(255, 16, 24, 32)), ([Math]::Max(1.5, $h * 0.09))
    $g.FillPath((New-Object System.Drawing.SolidBrush $cor), $p)
    $g.DrawPath($borda, $p)
    $fonte = New-Object System.Drawing.Font 'Segoe UI', ([single]($h * 0.58)), ([System.Drawing.FontStyle]::Bold), ([System.Drawing.GraphicsUnit]::Pixel)
    $fmt = New-Object System.Drawing.StringFormat
    $fmt.Alignment = 'Center'; $fmt.LineAlignment = 'Center'
    $rect = New-Object System.Drawing.RectangleF ([single]$x), ([single]($y + $h * 0.03)), ([single]$w), ([single]$h)
    $g.DrawString($texto, $fonte, (New-Object System.Drawing.SolidBrush ([System.Drawing.Color]::FromArgb(255, 16, 24, 32))), $rect, $fmt)
    $g.Dispose()
    $pasta = Split-Path -Parent $destino
    if (-not (Test-Path $pasta)) { New-Item -ItemType Directory -Force $pasta | Out-Null }
    $bmp.Save($destino, [System.Drawing.Imaging.ImageFormat]::Png)
    $bmp.Dispose()
    Write-Output "gerado $destino"
}

$canais = @(
    @{ nome = 'beta'; texto = 'BETA';  cor = [System.Drawing.Color]::FromArgb(255, 244, 205, 120) },  # cricri_warning
    @{ nome = 'dev';  texto = 'TESTE'; cor = [System.Drawing.Color]::FromArgb(255, 142, 221, 229) }   # cricri_link
)
foreach ($c in $canais) {
    $saida = Join-Path $raiz ("fusionApp\src\" + $c.nome + "\res")
    # adaptive (Android 8+): a camada de 432 px; a etiqueta fica dentro do circulo seguro de 66 dp (centro 216, raio 132)
    Desenhar-Etiqueta (Join-Path $res 'drawable-nodpi\icone_cricri_arte.png') (Join-Path $saida 'drawable-nodpi\icone_cricri_arte.png') $c.texto $c.cor 0.665 0.36
    # Android 7: os PNG por densidade (o icone inteiro e visivel, a etiqueta vai mais para baixo)
    foreach ($d in 'mdpi', 'hdpi', 'xhdpi', 'xxhdpi', 'xxxhdpi') {
        Desenhar-Etiqueta (Join-Path $res "mipmap-$d\app_icon.png") (Join-Path $saida "mipmap-$d\app_icon.png") $c.texto $c.cor 0.80 0.62
    }
}
