@echo off
setlocal
cd /d "%~dp0"
echo === Taskbar Touch R10.2-HF2 : reparation Windows uniquement ===
echo Les originaux seront sauvegardes hors du projet.
echo Le script corrigera les sources puis lancera un VRAI build .NET.
echo.
powershell.exe -NoProfile -ExecutionPolicy Bypass -File "%~dp0REPARER-COMPILATION-WINDOWS-HF2.ps1" -Build %*
set "RESULT=%ERRORLEVEL%"
echo.
if not "%RESULT%"=="0" echo [ECHEC] Conserver le journal et ne pas lancer l ancien EXE comme s il etait nouveau.
pause
exit /b %RESULT%
