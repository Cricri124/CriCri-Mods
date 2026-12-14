@echo off
rem CriCri Mods do SITE com o CriCri Natal, assinado com a SUA chave do site (a do 0.3.7).
rem 1 clique: pede a senha da chave (sem eco; nada vai para arquivo nem log), gera o APK e confere o certificado.
rem Mostra OK (pode mandar a coordenacao) ou NAO BATE (o APK e apagado). Nao publica nada.
cd /d "%~dp0"
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0ferramentas\gerar-apk-natal-site.ps1" %*
set codigo=%errorlevel%
if not "%codigo%"=="0" echo. & echo NAO TERMINOU (codigo %codigo%). Nada foi publicado.
pause
exit /b %codigo%
