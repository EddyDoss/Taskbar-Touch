@echo off
setlocal
cd /d "%~dp0"
powershell.exe -NoProfile -ExecutionPolicy Bypass -File "%~dp0scripts\EMPAQUETER-EXTENSION.ps1"
if errorlevel 1 (echo [ECHEC] Verifier les erreurs. & pause & exit /b 1)
echo [OK] Extension ZIP dans SORTIE\TaskbarTouch-Browser-Unpacked.zip
pause
