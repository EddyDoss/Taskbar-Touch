@echo off
setlocal
call "%~dp0TaskbarTouch-Android\BUILD-APK.cmd"
exit /b %errorlevel%
