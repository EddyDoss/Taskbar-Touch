@echo off
setlocal
cd /d "%~dp0"
echo === TASKBAR TOUCH - ANDROID APK ===
powershell.exe -NoProfile -ExecutionPolicy Bypass -File "%~dp0scripts\BUILD-APK.ps1"
if errorlevel 1 (
    echo.
    echo [ECHEC] Voir erreur ci-dessus.
    pause
    exit /b 1
)
echo.
echo [OK] APK dans SORTIE\TaskbarTouch-debug.apk
pause
