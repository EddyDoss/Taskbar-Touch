@echo off
cd /d "%~dp0.."
where node >nul 2>&1
if errorlevel 1 (
  echo [ERREUR] Installer Node.js pour lancer les tests automatiques.
  pause
  exit /b 1
)
node --test tests\*.test.mjs
if errorlevel 1 pause
