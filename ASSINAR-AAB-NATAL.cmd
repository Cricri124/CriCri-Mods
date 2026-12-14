@echo off
rem CriCri Mods da PLAY (teste fechado) com o CriCri Natal 0.1.1: assina o AAB da entrega com a SUA chave de UPLOAD.
rem Nao compila nada: confere o AAB (sha do SHA256SUMS, pacote, versionCode, Natal 800d70bc), pede a chave, o apelido, o SHA-256
rem do certificado de upload (do Play Console) e a senha (sem eco; nada vai para arquivo nem log), assina com o jarsigner e confere.
rem Mostra OK ou NAO BATE (o AAB assinado e apagado). Nao envia nada para a Play.
cd /d "%~dp0"
set "aab=C:\Users\chris\Downloads\cricriqol\natal-evento\entrega-aab-play-14-12\CriCri-Mods-0.4.1-natal-teste-fechado-SEM-ASSINATURA.aab"
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0ferramentas\gerar-apk-natal-site.ps1" -Aab "%aab%" %*
set codigo=%errorlevel%
if not "%codigo%"=="0" echo. & echo NAO TERMINOU (codigo %codigo%). Nada foi enviado.
pause
exit /b %codigo%
