# =====================================================================================================
#  CRICRI MODS DO SITE COM O NATAL, ASSINADO COM A SUA CHAVE  -  ASSINAR-APK-NATAL.cmd (1 clique)
#
#  (14/12) Versao do gerar-apk-final.ps1 para o APK do site (sabor site, br.com.cricribr.mods) com o CriCri Natal
#  (39520d9d) e o CriCriServidor a516a7ff, por cima do 0.3.7 do site. Gera o release, assina com a SUA chave do site
#  (CriCri-Mods-chave\cricri-mods.jks, a mesma do 0.3.7) e CONFERE o certificado: tem que ser o do 0.3.7
#  (df2256e7...19f1). Se nao bater, o APK NAO fica na pasta de saida (e apagado do build).
#
#  A senha e pedida aqui (sem eco), fica num SecureString e so vira texto na hora de entregar ao Gradle, que assina.
#  Ela nunca vai para arquivo, log ou tela; as variaveis sao apagadas no fim, e o Gradle roda sem daemon (nao fica
#  processo com ela). Este script nao le a chave: so confere que o arquivo existe.
#  Nao publica nada: o site, a VPS e o GitHub ficam como estao.
# =====================================================================================================
param(
  [string]$Chave = "$env:USERPROFILE\CriCri-Mods-chave\cricri-mods.jks",
  [string]$Apelido = "cricri-mods",
  [string]$Jdk = "$env:USERPROFILE\Ghidra\jdk-21.0.12.1+1",
  [string]$Sdk = "$env:USERPROFILE\Android\Sdk",
  [string]$Saida = "C:\Users\chris\Downloads\cricriqol\natal-evento\entrega-cliente-14-12\celular-assinar\saida",
  [string]$CertEsperado = "df2256e777fa96b61dbd5484a20d10219ef765fb91326faa3955e5b0840419f1",
  # SO PARA O TESTE DO PROPRIO SCRIPT: a senha de uma chave FALSA vem da variavel CRICRI_SENHA_FALSA (nunca a chave dele)
  [switch]$TesteComChaveFalsa
)
$ErrorActionPreference = "Stop"
$raiz = Split-Path -Parent $PSScriptRoot
Set-Location -LiteralPath $raiz
$natalSha = "39520d9dc8921a3185b36185ebeb906cc778105f8583ea21d88f752c6b9da2c8"
$servidorSha = "a516a7ff"

function Grande([string]$texto, [string]$cor) {
  $linha = "=" * 60
  Write-Host ""
  Write-Host $linha -ForegroundColor $cor
  Write-Host ""
  Write-Host ("        " + $texto) -ForegroundColor $cor
  Write-Host ""
  Write-Host $linha -ForegroundColor $cor
  Write-Host ""
}

# ---- conferencias antes (nada de senha ainda)
$chaveReal = [IO.Path]::GetFullPath("$env:USERPROFILE\CriCri-Mods-chave\cricri-mods.jks")
if ($TesteComChaveFalsa) {
  $c = [IO.Path]::GetFullPath($Chave)
  if ($c -ieq $chaveReal -or $c.StartsWith([IO.Path]::GetDirectoryName($chaveReal) + "\", [StringComparison]::OrdinalIgnoreCase)) {
    throw "MODO TESTE: o -Chave tem que ser uma chave FALSA fora de CriCri-Mods-chave (nunca a chave real)"
  }
}
if (-not (Test-Path -LiteralPath $Chave)) { throw "nao achei a chave $Chave" }
if (-not (Test-Path -LiteralPath "$Jdk\bin\java.exe")) { throw "nao achei o Java em $Jdk" }
$apksigner = Get-ChildItem (Join-Path $Sdk "build-tools\*\apksigner.bat") | Sort-Object FullName -Descending | Select-Object -First 1
$aapt = Get-ChildItem (Join-Path $Sdk "build-tools\*\aapt.exe") | Sort-Object FullName -Descending | Select-Object -First 1
if (-not $apksigner -or -not $aapt) { throw "nao achei o apksigner/aapt no Android SDK ($Sdk)" }
$sujo = & git -C $raiz status --porcelain
if ($sujo) { throw "o repositorio tem mudancas sem commit: o codigo publicado nao seria o deste APK." }
$marca = Join-Path $raiz "fusionApp\build\mods-de-teste.txt"
if ((Test-Path -LiteralPath $marca) -and ((Get-Content -LiteralPath $marca -TotalCount 1).Trim() -ne "oficial")) {
  throw "os mods do app sao de teste: rode 'node ferramentas/mods-de-teste.js volta' antes."
}
$mods = Join-Path $raiz "fusionApp\src\main\assets\mods"
if ((Get-FileHash -LiteralPath "$mods\CriCriNatal.dll" -Algorithm SHA256).Hash.ToLower() -ne $natalSha) { throw "o CriCriNatal.dll do app nao e o 39520d9d revisado" }
if (-not (Get-FileHash -LiteralPath "$mods\CriCriServidor.dll" -Algorithm SHA256).Hash.ToLower().StartsWith($servidorSha)) { throw "o CriCriServidor.dll do app nao e o a516a7ff" }
$commit = (& git -C $raiz rev-parse HEAD).Trim()
$codigo = "https://github.com/Cricri124/CriCri-Mods/tree/$commit"
$noGitHub = $false
try { $r = Invoke-WebRequest -Uri $codigo -Method Head -UseBasicParsing -TimeoutSec 20; $noGitHub = ($r.StatusCode -eq 200) } catch { }

Write-Host "CriCri Mods do site + CriCri Natal  (commit $($commit.Substring(0, 8)))" -ForegroundColor Cyan
Write-Host "Chave: $Chave  (apelido $Apelido)"
if ($TesteComChaveFalsa) {
  Write-Host "MODO TESTE: chave FALSA; este APK nunca vai para o site." -ForegroundColor Yellow
  $senha = $env:CRICRI_SENHA_FALSA
  if (-not $senha) { throw "MODO TESTE sem CRICRI_SENHA_FALSA" }
} else {
  $segura = Read-Host "Senha da chave do site (nao aparece)" -AsSecureString
  $bstr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($segura)
  try { $senha = [Runtime.InteropServices.Marshal]::PtrToStringBSTR($bstr) } finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($bstr) }
}

# ---- build + assinatura (o Gradle assina com o signingConfig "release", pelas variaveis de ambiente)
$apkDir = Join-Path $raiz "fusionApp\build\outputs\apk\site\release"
if (Test-Path -LiteralPath $apkDir) { Get-ChildItem -LiteralPath $apkDir -Filter *.apk | Remove-Item -Force }
$env:JAVA_HOME = $Jdk
$env:ANDROID_HOME = $Sdk
$env:KEYSTORE_PATH = $Chave
$env:KEY_ALIAS = $Apelido
$env:KEYSTORE_PASSWORD = $senha
$env:KEY_PASSWORD = $senha
$senha = $null
# O Gradle e o compilador do Kotlin rodam SEM daemon (o daemon herdaria a senha e ficaria vivo). Os processos que o build abre sao
# anotados pelo PID (filhos do gradlew, de pai em pai) enquanto ele roda; no fim, quem sobrou desses PIDs e fechado. Nunca pelo nome.
$filhos = @{}
function Anotar-Filhos([int]$raizPid) {
  $todos = @(Get-CimInstance Win32_Process -Property ProcessId, ParentProcessId, Name, CreationDate -ErrorAction SilentlyContinue)
  $fila = New-Object System.Collections.Generic.Queue[int]; $fila.Enqueue($raizPid)
  while ($fila.Count -gt 0) {
    $pai = $fila.Dequeue()
    foreach ($x in $todos) {
      if ($x.ParentProcessId -eq $pai -and $x.ProcessId -ne $raizPid -and -not $filhos.ContainsKey([int]$x.ProcessId)) {
        $filhos[[int]$x.ProcessId] = @{ Nome = $x.Name; Criado = $x.CreationDate }
        $fila.Enqueue([int]$x.ProcessId)
      }
    }
  }
}
try {
  $argsGradle = @(":fusionApp:assembleSiteRelease", "-PcricriSourceUrl=$codigo", "-PcricriPermitirDownloads=true",
    "-Pkotlin.compiler.execution.strategy=in-process", "--no-daemon", "--console=plain")
  $proc = Start-Process -FilePath (Join-Path $raiz "gradlew.bat") -ArgumentList $argsGradle -WorkingDirectory $raiz -NoNewWindow -PassThru
  $null = $proc.Handle
  while (-not $proc.WaitForExit(2000)) { Anotar-Filhos $proc.Id }
  $saiu = $proc.ExitCode
} finally {
  Remove-Item Env:KEYSTORE_PASSWORD, Env:KEY_PASSWORD, Env:KEYSTORE_PATH, Env:KEY_ALIAS -ErrorAction SilentlyContinue
  Remove-Item Env:CRICRI_SENHA_FALSA -ErrorAction SilentlyContinue
}
# os processos do build que ainda estao vivos (mesmo PID E mesma hora de criacao): fecha pelo PID
$sobrou = @()
foreach ($id in $filhos.Keys) {
  $x = Get-CimInstance Win32_Process -Filter "ProcessId = $id" -ErrorAction SilentlyContinue
  if ($x -and $x.CreationDate -eq $filhos[$id].Criado) { $sobrou += "$($x.Name) PID $id"; Stop-Process -Id $id -Force -ErrorAction SilentlyContinue }
}
Write-Host ("processos do build anotados: " + $filhos.Count + "; java.exe entre eles: " + @($filhos.Values | Where-Object { $_.Nome -ieq "java.exe" }).Count)
if ($sobrou.Count -gt 0) { Write-Host ("SOBRARAM processos do build, fechados pelo PID: " + ($sobrou -join ", ")) -ForegroundColor Yellow } else { Write-Host "nenhum processo do build ficou vivo" }
if ($saiu -ne 0) { Grande "FALHOU: o build nao saiu (codigo $saiu). Senha errada?" Red; exit 2 }
$apk = Get-ChildItem -LiteralPath $apkDir -Filter *.apk | Select-Object -First 1
if (-not $apk) { Grande "FALHOU: nao achei o APK de release" Red; exit 2 }

# ---- conferencia do certificado e da versao (le o APK assinado; nenhuma senha)
$certs = & $apksigner.FullName verify --print-certs $apk.FullName 2>&1 | Out-String
$m = [regex]::Match($certs, 'certificate SHA-256 digest:\s*([0-9a-f]{64})')
$cert = if ($m.Success) { $m.Groups[1].Value } else { "" }
$badging = & $aapt.FullName dump badging $apk.FullName 2>$null | Select-Object -First 1
$pacote = [regex]::Match($badging, "name='([^']+)'").Groups[1].Value
$vCode = [int][regex]::Match($badging, "versionCode='(\d+)'").Groups[1].Value
$vName = [regex]::Match($badging, "versionName='([^']+)'").Groups[1].Value
Write-Host "APK: $pacote  versao $vName (versionCode $vCode)"
Write-Host "certificado do APK:  $cert"
Write-Host "certificado do 0.3.7: $CertEsperado"
if ($cert -ne $CertEsperado.ToLower() -or $pacote -ne "br.com.cricribr.mods" -or $vCode -le 11) {
  Remove-Item -LiteralPath $apk.FullName -Force
  $porque = if ($cert -ne $CertEsperado.ToLower()) { "o certificado nao e o do 0.3.7" } elseif ($pacote -ne "br.com.cricribr.mods") { "o pacote nao e br.com.cricribr.mods" } else { "versionCode $vCode nao e maior que 11 (0.3.7)" }
  Grande "NAO BATE: $porque. O APK foi APAGADO." Red
  exit 3
}

New-Item -ItemType Directory -Force $Saida | Out-Null
$nome = "CriCri-Mods-$vName-natal.apk"
$final = Join-Path $Saida $nome
Copy-Item -LiteralPath $apk.FullName $final -Force
$sha = (Get-FileHash -LiteralPath $final -Algorithm SHA256).Hash.ToLower()
$linhas = @(
  "$sha  $nome",
  "pacote: $pacote  versao: $vName  versionCode: $vCode (o site tem o 0.3.7, versionCode 11)",
  "certificado SHA-256: $cert (= o do 0.3.7)",
  "mods: CriCriNatal $($natalSha.Substring(0, 8)), CriCriServidor $servidorSha",
  "codigo (GPL): $codigo" + $(if ($noGitHub) { "" } else { "  <- AINDA NAO ESTA NO GITHUB: fazer o push do galho antes de publicar" })
)
[IO.File]::WriteAllLines((Join-Path $Saida "sha256.txt"), $linhas)
Grande "OK: o certificado bate com o do 0.3.7" Green
Write-Host "APK: $final" -ForegroundColor Green
Write-Host "sha256: $sha"
Write-Host ""
Write-Host "Depois: avise a coordenacao que o APK esta pronto. NAO publique sozinho: o site so muda com o seu 'pode'." -ForegroundColor Yellow
if (-not $noGitHub) { Write-Host "Antes de publicar: o codigo deste APK ($($commit.Substring(0, 8))) tem que estar no GitHub (GPL)." -ForegroundColor Yellow }
exit 0
