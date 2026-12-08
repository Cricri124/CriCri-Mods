# =====================================================================================================
#  AAB FINAL DA PLAY STORE (canal STABLE)  -  rode pelo GERAR-AAB-FINAL.cmd da raiz.
#
#  Pede no terminal o caminho da chave de UPLOAD (upload-cricri.jks), o apelido e as senhas (sem eco). As senhas
#  so vivem na memoria deste processo durante o build: nunca vao para arquivo nem para log.
#  Depois roda o gerar-aab-stable.sh, confere a assinatura (jarsigner -verify), o alinhamento de 16 KB e o
#  versionCode, e mostra onde ficou o .aab. Nao envia nada para lugar nenhum.
#
#  Travas (GPL-3.0 do Fusion Core: o codigo de CADA versao distribuida tem que estar publicado):
#    - o endereco do codigo desta versao tem que abrir (https, HTTP 200) - padrao: o commit atual no GitHub;
#    - o repositorio nao pode ter mudanca sem commit.
#  -Teste: prova com a chave de TESTE (C:\Users\chris\CriCri-PlayStore-teste), sem perguntar nada e sem endereco do
#  codigo: o AAB sai com "-TESTE-sem-codigo" no nome e NAO pode ir para a Play.
# =====================================================================================================
param(
  [switch]$Teste,
  [string]$Versao = "0.4.0",
  [string]$Jdk = "$env:USERPROFILE\Ghidra\jdk-21.0.12.1+1",
  [string]$Sdk = "$env:USERPROFILE\Android\Sdk",
  [string]$Bash = "C:\Program Files\Git\bin\bash.exe"
)
$ErrorActionPreference = "Stop"
$raiz = Split-Path -Parent $PSScriptRoot
Set-Location -LiteralPath $raiz

function Ler-Segredo([string]$pergunta) {
  $s = Read-Host $pergunta -AsSecureString
  $b = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($s)
  try { return [Runtime.InteropServices.Marshal]::PtrToStringBSTR($b) } finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($b) }
}

if (-not (Test-Path -LiteralPath $Bash)) { throw "nao achei o Git Bash em $Bash" }
if (-not (Test-Path -LiteralPath "$Jdk\bin\jarsigner.exe")) { throw "nao achei o Java em $Jdk (use -Jdk <pasta do JDK>)" }
$marca = Join-Path $raiz "fusionApp\build\mods-de-teste.txt"
if ((Test-Path -LiteralPath $marca) -and ((Get-Content -LiteralPath $marca -TotalCount 1).Trim() -ne "oficial")) {
  throw "os mods do app sao de teste: rode 'node ferramentas/mods-de-teste.js volta' antes."
}

$codigo = ""
if ($Teste) {
  $p = @{}
  Get-Content -LiteralPath "C:\Users\chris\CriCri-PlayStore-teste\assinatura-TESTE.properties" |
    Where-Object { $_ -match '^\s*([A-Za-z]+)\s*=\s*(.*)$' } | ForEach-Object { $p[$Matches[1]] = $Matches[2].Trim() }
  $jks = $p.storeFile; $apelido = $p.keyAlias; $senhaLoja = $p.storePassword; $senhaChave = $p.keyPassword
  Write-Host "MODO TESTE: chave de TESTE, sem endereco do codigo (o AAB NAO serve para a Play)." -ForegroundColor Yellow
} else {
  $sujo = & git -C $raiz status --porcelain
  if ($sujo) { throw "o repositorio tem mudancas sem commit: o codigo publicado nao seria o deste AAB. Faca o commit e o push antes." }
  $commit = (& git -C $raiz rev-parse HEAD).Trim()
  $padrao = "https://github.com/Cricri124/CriCri-Mods/tree/$commit"
  $codigo = Read-Host "Endereco do codigo desta versao [Enter = $padrao]"
  if (-not $codigo) { $codigo = $padrao }
  if ($codigo -notmatch '^https://') { throw "o endereco do codigo tem que ser https://" }
  try { $r = Invoke-WebRequest -Uri $codigo -Method Head -UseBasicParsing -TimeoutSec 20 } catch { $r = $null }
  if (-not $r -or $r.StatusCode -ne 200) { throw "o endereco $codigo nao abre: faca o push deste commit para o GitHub publico antes (GPL)." }
  $v = Read-Host "Versao do app [Enter = $Versao]"
  if ($v) { $Versao = $v }
  $padraoJks = "$env:USERPROFILE\chaves\upload-cricri.jks"
  $jks = Read-Host "Chave de upload [Enter = $padraoJks]"
  if (-not $jks) { $jks = $padraoJks }
  $jks = $jks.Trim('"', ' ')
  if (-not (Test-Path -LiteralPath $jks)) { throw "nao achei a chave $jks" }
  $apelido = Read-Host "Apelido (alias) da chave [Enter = upload]"
  if (-not $apelido) { $apelido = "upload" }
  if (-not $env:CRICRI_FAIXA) {
    $f = Read-Host "AAB do TESTE FECHADO (testers, BETA TESTER)? [Enter = sim / n = producao]"
    if ($f -notmatch '^[nN]') { $env:CRICRI_FAIXA = "teste-fechado" }
  }
  $senhaLoja = Ler-Segredo "Senha do arquivo .jks (nao aparece)"
  $senhaChave = Ler-Segredo "Senha da chave (Enter = a mesma)"
  if (-not $senhaChave) { $senhaChave = $senhaLoja }
}

$env:JAVA_HOME = $Jdk
$env:ANDROID_HOME = $Sdk
$env:KEYSTORE_PATH = $jks
$env:KEY_ALIAS = $apelido
$env:KEYSTORE_PASSWORD = $senhaLoja
$env:KEY_PASSWORD = $senhaChave
$senhaLoja = $null; $senhaChave = $null
try {
  $argumentos = @("gerar-aab-stable.sh", "--ambiente", $Versao)
  if ($codigo) { $argumentos += $codigo }
  & $Bash @argumentos
  if ($LASTEXITCODE -ne 0) { throw "o AAB nao saiu (codigo $LASTEXITCODE)" }
} finally {
  Remove-Item Env:KEYSTORE_PASSWORD, Env:KEY_PASSWORD, Env:KEYSTORE_PATH, Env:KEY_ALIAS -ErrorAction SilentlyContinue
}

$aab = Get-ChildItem -LiteralPath (Join-Path $raiz "build\play") -Filter "CriCri-Mods-$Versao-stable*.aab" |
  Sort-Object LastWriteTime -Descending | Select-Object -First 1
$verif = & "$Jdk\bin\jarsigner.exe" -verify $aab.FullName 2>&1 | Out-String
if ($verif -notmatch "jar verified") { throw "a assinatura do AAB NAO conferiu: $verif" }
Write-Host ""
Write-Host "OK: assinatura conferida (jarsigner -verify)." -ForegroundColor Green
Write-Host "AAB: $($aab.FullName)" -ForegroundColor Green
Write-Host "sha256: $((Get-FileHash -LiteralPath $aab.FullName -Algorithm SHA256).Hash.ToLower())"
if ($Teste) { Write-Host "(TESTE: este AAB nao vai para a Play.)" -ForegroundColor Yellow }
