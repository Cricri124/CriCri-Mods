# =====================================================================================================
#  CRICRI MODS DO SITE COM O NATAL, ASSINADO COM A SUA CHAVE  -  ASSINAR-APK-NATAL.cmd (1 clique)
#
#  (14/12) Versao do gerar-apk-final.ps1 para o APK do site (sabor site, br.com.cricribr.mods) com o CriCri Natal
#  (0.1.1, 800d70bc; antes 39520d9d) e o CriCriServidor a516a7ff, por cima do 0.3.7 do site. Gera o release, assina com a SUA chave do site
#  (CriCri-Mods-chave\cricri-mods.jks, a mesma do 0.3.7) e CONFERE o certificado: tem que ser o do 0.3.7
#  (df2256e7...19f1). Se nao bater, o APK NAO fica na pasta de saida (e apagado do build).
#
#  A senha e pedida aqui (sem eco), fica num SecureString e so vira texto na hora de entregar ao Gradle, que assina.
#  Ela nunca vai para arquivo, log ou tela; as variaveis sao apagadas no fim, e o Gradle roda sem daemon (nao fica
#  processo com ela). Este script nao le a chave: so confere que o arquivo existe.
#  Nao publica nada: o site, a VPS e o GitHub ficam como estao.
#
#  (14/12) -Aab <arquivo .aab SEM assinatura> (ASSINAR-AAB-NATAL.cmd): NAO compila nada. Confere o AAB da entrega (sha do
#  SHA256SUMS ao lado, pacote da Play br.com.cricribr.cricrimods, versionCode >= 15, CriCriNatal 800d70bc versao 0.1.1),
#  assina com a sua chave de UPLOAD da Play (jarsigner; a senha vai pelo ambiente do jarsigner, nunca na linha de comando)
#  e confere o certificado com o SHA-256 que voce copia do Play Console (Enter = df2256e7...19f1, a chave do site).
#  Se nao bater, o AAB assinado e apagado. Nao envia nada para a Play.
# =====================================================================================================
param(
  [string]$Chave = "$env:USERPROFILE\CriCri-Mods-chave\cricri-mods.jks",
  [string]$Apelido = "cricri-mods",
  [string]$Jdk = "$env:USERPROFILE\Ghidra\jdk-21.0.12.1+1",
  [string]$Sdk = "$env:USERPROFILE\Android\Sdk",
  [string]$Saida = "$env:USERPROFILE\Downloads\cricriqol\natal-evento\entrega-cliente-14-12\celular-assinar\saida",
  [string]$CertEsperado = "df2256e777fa96b61dbd5484a20d10219ef765fb91326faa3955e5b0840419f1",
  # SO PARA O TESTE DO PROPRIO SCRIPT: a senha de uma chave FALSA vem da variavel CRICRI_SENHA_FALSA (nunca a chave dele)
  [switch]$TesteComChaveFalsa,
  # (14/12) modo AAB da Play: o AAB sem assinatura da entrega; so assina e confere (nao compila)
  [string]$Aab = "",
  [string]$CertUpload = "",
  [int]$MinVersionCode = 15,
  [string]$PacotePlay = "br.com.cricribr.cricrimods"
)
$ErrorActionPreference = "Stop"
$raiz = Split-Path -Parent $PSScriptRoot
Set-Location -LiteralPath $raiz
$natalSha = "800d70bc51af96f57de7dfe264a791c8bbeb1d46b1f09b09bc0bfa9d34c5bdc8"
$natalVersao = "0.1.1"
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
# pastas das chaves reais dele (a do site e a de upload da Play): o modo teste recusa qualquer arquivo dentro delas
$pastasReais = @([IO.Path]::GetDirectoryName($chaveReal), [IO.Path]::GetFullPath("$env:USERPROFILE\chaves"))
if ($TesteComChaveFalsa) {
  $c = [IO.Path]::GetFullPath($Chave)
  foreach ($pr in $pastasReais) {
    if ($c -ieq $chaveReal -or $c.StartsWith($pr + "\", [StringComparison]::OrdinalIgnoreCase)) {
      throw "MODO TESTE: o -Chave tem que ser uma chave FALSA fora de CriCri-Mods-chave e de chaves (nunca a chave real)"
    }
  }
}

# =====================================================================================================
#  MODO AAB (Play, teste fechado): confere, assina com jarsigner e confere o certificado. Nao compila.
# =====================================================================================================
function Ler-Aab([string]$arquivo, [string]$aapt2) {
  # le pacote/versao do manifesto (proto) do modulo base com o aapt2, e o CriCriNatal + mods.json de dentro do AAB
  Add-Type -AssemblyName System.IO.Compression, System.IO.Compression.FileSystem
  $tmp = Join-Path ([IO.Path]::GetTempPath()) ("cricri-aab-" + [Guid]::NewGuid().ToString("N"))
  New-Item -ItemType Directory -Force $tmp | Out-Null
  try {
    $zip = [IO.Compression.ZipFile]::OpenRead($arquivo)
    try {
      $base = Join-Path $tmp "base.zip"
      $saidaZip = [IO.Compression.ZipFile]::Open($base, "Create")
      try {
        foreach ($par in @(@("base/manifest/AndroidManifest.xml", "AndroidManifest.xml"), @("base/resources.pb", "resources.pb"))) {
          $e = $zip.GetEntry($par[0]); if (-not $e) { throw "o AAB nao tem $($par[0])" }
          $d = $saidaZip.CreateEntry($par[1]); $o = $d.Open(); $i = $e.Open()
          try { $i.CopyTo($o) } finally { $i.Dispose(); $o.Dispose() }
        }
      } finally { $saidaZip.Dispose() }
      $dll = $zip.GetEntry("base/assets/mods/CriCriNatal.dll"); $json = $zip.GetEntry("base/assets/mods/mods.json")
      if (-not $dll -or -not $json) { throw "o AAB nao tem o CriCriNatal.dll ou o mods.json" }
      $dllArq = Join-Path $tmp "CriCriNatal.dll"
      [IO.Compression.ZipFileExtensions]::ExtractToFile($dll, $dllArq)
      $r = New-Object IO.StreamReader($json.Open(), [Text.Encoding]::UTF8); try { $textoJson = $r.ReadToEnd() } finally { $r.Dispose() }
    } finally { $zip.Dispose() }
    $badging = (& $aapt2 dump badging $base 2>$null | Select-Object -First 1) -join ""
    $natal = (ConvertFrom-Json $textoJson).mods | Where-Object { $_.id -eq "com.cricri.natal" }
    return [pscustomobject]@{
      Pacote = [regex]::Match($badging, "name='([^']+)'").Groups[1].Value
      VersionCode = [int]("0" + [regex]::Match($badging, "versionCode='(\d+)'").Groups[1].Value)
      VersionName = [regex]::Match($badging, "versionName='([^']+)'").Groups[1].Value
      NatalSha = (Get-FileHash -LiteralPath $dllArq -Algorithm SHA256).Hash.ToLower()
      NatalVersao = $natal.version
      NatalShaJson = $natal.sha256
    }
  } finally { Remove-Item -LiteralPath $tmp -Recurse -Force -ErrorAction SilentlyContinue }
}

if ($Aab) {
  $Aab = [IO.Path]::GetFullPath($Aab.Trim('"', ' '))
  if (-not (Test-Path -LiteralPath $Aab)) { throw "nao achei o AAB $Aab" }
  if (-not (Test-Path -LiteralPath "$Jdk\bin\jarsigner.exe")) { throw "nao achei o Java em $Jdk" }
  $aapt2 = Get-ChildItem (Join-Path $Sdk "build-tools\*\aapt2.exe") | Sort-Object FullName -Descending | Select-Object -First 1
  if (-not $aapt2) { throw "nao achei o aapt2 no Android SDK ($Sdk)" }
  $pastaAab = Split-Path -Parent $Aab
  if (-not $PSBoundParameters.ContainsKey("Saida")) { $Saida = Join-Path $pastaAab "assinado" }

  # 1) o AAB e o da entrega (sha no SHA256SUMS ao lado)
  $somas = Join-Path $pastaAab "SHA256SUMS"
  if (-not (Test-Path -LiteralPath $somas)) { throw "nao achei o SHA256SUMS ao lado do AAB" }
  $nomeAab = Split-Path -Leaf $Aab
  $linhaSoma = Get-Content -LiteralPath $somas | Where-Object { $_ -match ("^([0-9a-f]{64})\s+\*?" + [regex]::Escape($nomeAab) + "$") } | Select-Object -First 1
  if (-not $linhaSoma) { throw "o SHA256SUMS nao tem a linha do $nomeAab" }
  $shaEsperado = $linhaSoma.Substring(0, 64)
  $shaAab = (Get-FileHash -LiteralPath $Aab -Algorithm SHA256).Hash.ToLower()
  if ($shaAab -ne $shaEsperado) { Grande "NAO BATE: o AAB nao e o da entrega (sha $($shaAab.Substring(0, 8)))" Red; exit 3 }
  & "$Jdk\bin\jarsigner.exe" -verify $Aab 2>&1 | Out-String | ForEach-Object { if ($_ -notmatch "jar is unsigned") { throw "o AAB da entrega ja vem assinado (devia vir sem assinatura)" } }

  # 2) o que tem dentro: pacote da Play, versionCode, CriCri Natal 800d70bc 0.1.1
  $info = Ler-Aab $Aab $aapt2.FullName
  Write-Host "AAB: $nomeAab  (sha $($shaAab.Substring(0, 8)))" -ForegroundColor Cyan
  Write-Host "pacote $($info.Pacote)  versao $($info.VersionName)  versionCode $($info.VersionCode)"
  Write-Host "CriCri Natal: versao $($info.NatalVersao)  dll $($info.NatalSha.Substring(0, 8))"
  if ($info.Pacote -ne $PacotePlay) { Grande "NAO BATE: o pacote e $($info.Pacote), nao $PacotePlay" Red; exit 3 }
  if ($info.VersionCode -lt $MinVersionCode) { Grande "NAO BATE: versionCode $($info.VersionCode) menor que $MinVersionCode" Red; exit 3 }
  if ($info.NatalSha -ne $natalSha -or $info.NatalShaJson -ne $natalSha -or $info.NatalVersao -ne $natalVersao) {
    Grande "NAO BATE: o CriCri Natal de dentro nao e o 800d70bc $natalVersao" Red; exit 3
  }

  # 3) chave, apelido, certificado esperado e senha
  if ($TesteComChaveFalsa) {
    Write-Host "MODO TESTE: chave FALSA; este AAB nunca vai para a Play." -ForegroundColor Yellow
    if (-not $CertUpload) { throw "MODO TESTE sem -CertUpload" }
    $senha = $env:CRICRI_SENHA_FALSA
    if (-not $senha) { throw "MODO TESTE sem CRICRI_SENHA_FALSA" }
  } else {
    if (-not $PSBoundParameters.ContainsKey("Chave")) {
      $padraoJks = "$env:USERPROFILE\chaves\upload-cricri.jks"
      $Chave = Read-Host "Sua chave de UPLOAD da Play [Enter = $padraoJks]"
      if (-not $Chave) { $Chave = $padraoJks }
      $Chave = $Chave.Trim('"', ' ')
    }
    if (-not $PSBoundParameters.ContainsKey("Apelido")) {
      $Apelido = Read-Host "Apelido (alias) da chave [Enter = upload]"
      if (-not $Apelido) { $Apelido = "upload" }
    }
    if (-not $CertUpload) {
      Write-Host "No Play Console: Testar e lancar > Configuracao > Integridade do app > 'Certificado da chave de upload' > SHA-256."
      $CertUpload = Read-Host "Cole aqui o SHA-256 do certificado de upload [Enter = df2256e7...19f1, a chave do site]"
      if (-not $CertUpload) { $CertUpload = $CertEsperado }
    }
  }
  $CertUpload = ($CertUpload -replace '[:\s]', '').ToLower()
  if ($CertUpload -notmatch '^[0-9a-f]{64}$') { throw "o SHA-256 do certificado tem que ter 64 digitos hexadecimais" }
  if (-not (Test-Path -LiteralPath $Chave)) { throw "nao achei a chave $Chave" }
  if (-not $TesteComChaveFalsa) {
    $segura = Read-Host "Senha da chave de upload (nao aparece)" -AsSecureString
    $bstr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($segura)
    try { $senha = [Runtime.InteropServices.Marshal]::PtrToStringBSTR($bstr) } finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($bstr) }
  }

  # 4) assina (jarsigner le a senha do ambiente: -storepass:env / -keypass:env; nada na linha de comando)
  New-Item -ItemType Directory -Force $Saida | Out-Null
  $assinado = Join-Path $Saida ($nomeAab -replace '-SEM-ASSINATURA', '' -replace '\.aab$', '-assinado.aab')
  if (Test-Path -LiteralPath $assinado) { Remove-Item -LiteralPath $assinado -Force }
  $logJs = Join-Path ([IO.Path]::GetTempPath()) ("cricri-jarsigner-" + [Guid]::NewGuid().ToString("N") + ".txt")
  $env:CRICRI_AAB_SENHA = $senha
  $senha = $null
  $proc = $null
  try {
    $argsJs = @("-keystore", "`"$Chave`"", "-storepass:env", "CRICRI_AAB_SENHA", "-keypass:env", "CRICRI_AAB_SENHA",
      "-sigalg", "SHA256withRSA", "-digestalg", "SHA-256", "-signedjar", "`"$assinado`"", "`"$Aab`"", "`"$Apelido`"")
    $proc = Start-Process -FilePath "$Jdk\bin\jarsigner.exe" -ArgumentList $argsJs -NoNewWindow -PassThru -RedirectStandardOutput $logJs
    $null = $proc.Handle
    $proc.WaitForExit()
    $saiu = $proc.ExitCode
  } finally {
    Remove-Item Env:CRICRI_AAB_SENHA, Env:CRICRI_SENHA_FALSA -ErrorAction SilentlyContinue
    if ($proc -and -not $proc.HasExited) { Stop-Process -Id $proc.Id -Force -ErrorAction SilentlyContinue; Write-Host "fechei o jarsigner que este script abriu (PID $($proc.Id))" }
  }
  $saidaJs = if (Test-Path -LiteralPath $logJs) { Get-Content -LiteralPath $logJs -Raw } else { "" }
  Remove-Item -LiteralPath $logJs -Force -ErrorAction SilentlyContinue
  if ($saiu -ne 0 -or -not (Test-Path -LiteralPath $assinado)) {
    if (Test-Path -LiteralPath $assinado) { Remove-Item -LiteralPath $assinado -Force }
    Grande "FALHOU: o jarsigner nao assinou (codigo $saiu). Senha ou apelido errado?" Red
    if ($saidaJs) { Write-Host $saidaJs.Trim() }
    exit 2
  }

  # 5) confere a assinatura e o certificado (le o AAB assinado; nenhuma senha)
  $verif = & "$Jdk\bin\jarsigner.exe" -verify $assinado 2>&1 | Out-String
  $impresso = & "$Jdk\bin\keytool.exe" -printcert -jarfile $assinado 2>&1 | Out-String
  $m = [regex]::Match($impresso, 'SHA256:\s*([0-9A-Fa-f:]{95})')
  $cert = if ($m.Success) { ($m.Groups[1].Value -replace ':', '').ToLower() } else { "" }
  Write-Host "certificado do AAB:      $cert"
  Write-Host "certificado de upload:   $CertUpload"
  if ($verif -notmatch "jar verified" -or $cert -ne $CertUpload) {
    Remove-Item -LiteralPath $assinado -Force
    $porque = if ($verif -notmatch "jar verified") { "a assinatura nao conferiu (jarsigner -verify)" } else { "o certificado nao e o de upload informado" }
    Grande "NAO BATE: $porque. O AAB assinado foi APAGADO." Red
    Write-Host "Se a sua chave de upload e outra, copie o SHA-256 do 'Certificado da chave de upload' no Play Console e rode de novo." -ForegroundColor Yellow
    exit 3
  }
  $shaAss = (Get-FileHash -LiteralPath $assinado -Algorithm SHA256).Hash.ToLower()
  [IO.File]::WriteAllLines((Join-Path $Saida "sha256.txt"), @(
    "$shaAss  $(Split-Path -Leaf $assinado)",
    "AAB sem assinatura: $shaAab  $nomeAab",
    "pacote: $($info.Pacote)  versao: $($info.VersionName)  versionCode: $($info.VersionCode)",
    "certificado SHA-256: $cert (= o de upload informado)",
    "CriCri Natal $natalVersao ($($natalSha.Substring(0, 8)))"))
  Grande "OK: AAB assinado e o certificado bate" Green
  Write-Host "AAB assinado: $assinado" -ForegroundColor Green
  Write-Host "sha256: $shaAss"
  Write-Host ""
  Write-Host "Depois: Play Console > Teste fechado > Criar versao > enviar este .aab. A revisao do Google leva de horas a dias." -ForegroundColor Yellow
  exit 0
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
if ((Get-FileHash -LiteralPath "$mods\CriCriNatal.dll" -Algorithm SHA256).Hash.ToLower() -ne $natalSha) { throw "o CriCriNatal.dll do app nao e o 800d70bc (0.1.1)" }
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
# O Gradle e o compilador do Kotlin rodam SEM daemon (o daemon herdaria a senha e ficaria vivo). O script so fecha o processo que ELE
# abriu (o gradlew), pelo PID guardado na hora do Start-Process, e so se ainda estiver vivo. Nada por nome, nada de varrer filhos.
try {
  $argsGradle = @(":fusionApp:assembleSiteRelease", "-PcricriSourceUrl=$codigo", "-PcricriPermitirDownloads=true",
    "-Pkotlin.compiler.execution.strategy=in-process", "--no-daemon", "--console=plain")
  $proc = Start-Process -FilePath (Join-Path $raiz "gradlew.bat") -ArgumentList $argsGradle -WorkingDirectory $raiz -NoNewWindow -PassThru
  $null = $proc.Handle
  $proc.WaitForExit()
  $saiu = $proc.ExitCode
} finally {
  Remove-Item Env:KEYSTORE_PASSWORD, Env:KEY_PASSWORD, Env:KEYSTORE_PATH, Env:KEY_ALIAS -ErrorAction SilentlyContinue
  Remove-Item Env:CRICRI_SENHA_FALSA -ErrorAction SilentlyContinue
  if ($proc -and -not $proc.HasExited) { Stop-Process -Id $proc.Id -Force -ErrorAction SilentlyContinue; Write-Host "fechei o gradlew que este script abriu (PID $($proc.Id))" }
  # se algum daemon do Gradle tivesse ficado (nao deve, com --no-daemon), o proprio projeto o para (as variaveis da senha ja sairam)
  & (Join-Path $raiz "gradlew.bat") --stop *> $null
}
# nada e fechado aqui: se ainda houver algum java.exe no PC, so o aviso
if (@(Get-CimInstance Win32_Process -Filter "Name = 'java.exe'" -ErrorAction SilentlyContinue).Count -gt 0) {
  Write-Host "Ainda ha java.exe aberto no PC (pode ser de outro programa). Se quiser ter certeza de que a senha saiu da memoria, reinicie o PC." -ForegroundColor Yellow
} else { Write-Host "nenhum java.exe aberto no fim" }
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
