# CriCri Mods (06/12/2026): RASCUNHO dos graficos da ficha da Play, so com a arte do CriCri que ja esta no app + texto desenhado por
# codigo. Nada de IA, nada do Among Us (logo, tripulante, capturas de marketing). Ele aprova antes de usar.
#   loja/icone-512.png        icone da loja (512x512, PNG 32 bits; a Play arredonda os cantos sozinha)
#   loja/banner-1024x500.png  grafico de recursos (feature graphic), 1024x500, sem transparencia
# Uso: powershell -ExecutionPolicy Bypass -File ferramentas\gerar-materiais-loja.ps1
# Arquivo so com ASCII de proposito (PowerShell 5.1).
$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.Drawing
$raiz = Split-Path -Parent $PSScriptRoot
$arte = Join-Path $raiz 'fusionApp\src\main\res\drawable-nodpi\icone_cricri_arte.png'
$saida = Join-Path $raiz 'docs\play-store\loja'
if (-not (Test-Path $saida)) { New-Item -ItemType Directory -Force $saida | Out-Null }
$fundo = [System.Drawing.Color]::FromArgb(255, 16, 24, 32)       # cricri_fundo
$laranja = [System.Drawing.Color]::FromArgb(255, 255, 134, 82)   # cricri_accent
$texto = [System.Drawing.Color]::FromArgb(255, 244, 247, 248)    # cricri_texto
$secund = [System.Drawing.Color]::FromArgb(255, 184, 199, 206)   # cricri_secundario

function Novo-Grafico([int]$w, [int]$h) {
    $bmp = New-Object System.Drawing.Bitmap $w, $h, ([System.Drawing.Imaging.PixelFormat]::Format32bppArgb)
    $g = [System.Drawing.Graphics]::FromImage($bmp)
    $g.SmoothingMode = 'AntiAlias'; $g.InterpolationMode = 'HighQualityBicubic'; $g.TextRenderingHint = 'AntiAliasGridFit'
    return @($bmp, $g)
}
function Retangulo-Arredondado([single]$x, [single]$y, [single]$w, [single]$h, [single]$r) {
    $p = New-Object System.Drawing.Drawing2D.GraphicsPath
    $p.AddArc($x, $y, 2 * $r, 2 * $r, 180, 90)
    $p.AddArc($x + $w - 2 * $r, $y, 2 * $r, 2 * $r, 270, 90)
    $p.AddArc($x + $w - 2 * $r, $y + $h - 2 * $r, 2 * $r, 2 * $r, 0, 90)
    $p.AddArc($x, $y + $h - 2 * $r, 2 * $r, 2 * $r, 90, 90)
    $p.CloseFigure()
    return $p
}

$img = [System.Drawing.Image]::FromFile($arte)

# 1) icone 512: a arte inteira (a mesma do icone do app), sem moldura
$r = Novo-Grafico 512 512; $bmp = $r[0]; $g = $r[1]
$g.DrawImage($img, 0, 0, 512, 512)
$g.Dispose(); $bmp.Save((Join-Path $saida 'icone-512.png'), [System.Drawing.Imaging.ImageFormat]::Png); $bmp.Dispose()

# 2) banner 1024x500: fundo do app, arte arredondada a esquerda, nome e frase a direita
$r = Novo-Grafico 1024 500; $bmp = $r[0]; $g = $r[1]
$g.Clear($fundo)
# brilho suave atras da arte
$brilho = New-Object System.Drawing.Drawing2D.GraphicsPath
$brilho.AddEllipse(30, 20, 460, 460)
$pb = New-Object System.Drawing.Drawing2D.PathGradientBrush $brilho
$pb.CenterColor = [System.Drawing.Color]::FromArgb(90, 255, 134, 82)
$pb.SurroundColors = @([System.Drawing.Color]::FromArgb(0, 16, 24, 32))
$g.FillPath($pb, $brilho)
$caminho = Retangulo-Arredondado 90 80 340 340 78
$g.SetClip($caminho)
$g.DrawImage($img, 90, 80, 340, 340)
$g.ResetClip()
$g.DrawPath((New-Object System.Drawing.Pen $laranja, 6), $caminho)
$fTitulo = New-Object System.Drawing.Font 'Segoe UI', 76, ([System.Drawing.FontStyle]::Bold), ([System.Drawing.GraphicsUnit]::Pixel)
$fFrase = New-Object System.Drawing.Font 'Segoe UI', 32, ([System.Drawing.FontStyle]::Regular), ([System.Drawing.GraphicsUnit]::Pixel)
$fSelo = New-Object System.Drawing.Font 'Segoe UI', 26, ([System.Drawing.FontStyle]::Bold), ([System.Drawing.GraphicsUnit]::Pixel)
$g.DrawString('CriCri', $fTitulo, (New-Object System.Drawing.SolidBrush $texto), 480, 120)
$g.DrawString('Mods', $fTitulo, (New-Object System.Drawing.SolidBrush $laranja), 480, 200)
$g.DrawString('Os mods do CriCri, num toque.', $fFrase, (New-Object System.Drawing.SolidBrush $secund), 486, 300)
$selo = Retangulo-Arredondado 486 360 330 52 26
$g.FillPath((New-Object System.Drawing.SolidBrush $laranja), $selo)
$fmt = New-Object System.Drawing.StringFormat; $fmt.Alignment = "Center"; $fmt.LineAlignment = "Center"; $fmt.FormatFlags = [System.Drawing.StringFormatFlags]::NoWrap
$g.DrawString('JOGUE NO CRICRI BR', $fSelo, (New-Object System.Drawing.SolidBrush $fundo), (New-Object System.Drawing.RectangleF 486, 362, 330, 52), $fmt)
$g.Dispose()
# a Play recusa transparencia no grafico de recursos: grava em 24 bits
$final = New-Object System.Drawing.Bitmap 1024, 500, ([System.Drawing.Imaging.PixelFormat]::Format24bppRgb)
$gf = [System.Drawing.Graphics]::FromImage($final); $gf.DrawImage($bmp, 0, 0, 1024, 500); $gf.Dispose()
$final.Save((Join-Path $saida 'banner-1024x500.png'), [System.Drawing.Imaging.ImageFormat]::Png)
$final.Dispose(); $bmp.Dispose(); $img.Dispose()
Write-Output "gerado $saida"
