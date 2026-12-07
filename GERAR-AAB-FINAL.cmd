@echo off
rem CriCri Mods - AAB final da Play Store (canal STABLE), assinado com a SUA chave de UPLOAD.
rem Pede no terminal o caminho do upload-cricri.jks e as senhas (sem eco; nada vai para arquivo nem log).
rem Antes: commit e push deste codigo para o GitHub publico (o script confere). Nao envia nada para a Play.
rem Prova com a chave de TESTE: GERAR-AAB-FINAL.cmd -Teste
cd /d "%~dp0"
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0ferramentas\gerar-aab-final.ps1" %*
set codigo=%errorlevel%
if not "%codigo%"=="0" echo. & echo FALHOU (codigo %codigo%). Nada foi enviado.
pause
exit /b %codigo%
