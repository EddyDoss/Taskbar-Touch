@echo off
setlocal
cd /d "%~dp0"
echo === Taskbar Touch - EXE Windows x64 autonome (.NET 8) ===
where dotnet >nul 2>nul || (echo ERREUR : SDK .NET introuvable. & pause & exit /b 1)
dotnet --version
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0scripts\PUBLIER-EXE-PORTABLE.ps1"
if errorlevel 1 (echo. & echo [ECHEC] Ne pas utiliser un binaire de sortie precedent. & pause & exit /b 1)
echo. & echo [OK] Un seul EXE dans SORTIE : TaskbarTouch.Agent.exe
pause
