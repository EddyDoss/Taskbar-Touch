@echo off
setlocal
where kotlinc >nul 2>nul
if errorlevel 1 (
  echo Kotlin CLI n'est pas installe : tests optionnels (Gradle suffit pour compiler l'APK).
  exit /b 0
)
set "R=%~dp0.."
set "S=%R%\app\src\main\java\com\taskbartouch\app"
kotlinc "%S%\AppIdentity.kt" "%S%\TaskbarActionPolicy.kt" "%S%\WindowActionPlanner.kt" "%S%\TaskbarLogic.kt" "%S%\ScreenTargetLayout.kt" "%~dp0FixturesForTests.kt" "%S%\DiscoveryWire.kt" "%S%\WireProtocol.kt" "%S%\ConnectionAddress.kt" "%~dp0TestTaskbar.kt" -include-runtime -d "%TEMP%\taskbar-touch-logic-tests.jar"
if errorlevel 1 exit /b 1
java -jar "%TEMP%\taskbar-touch-logic-tests.jar"

rem R9.2 regression: champs null, AUMID et groupes applicatifs
kotlinc "%S%\AppIdentity.kt" "%S%\TaskbarActionPolicy.kt" "%S%\WindowActionPlanner.kt" "%S%\TaskbarLogic.kt" "%S%\ScreenTargetLayout.kt" "%~dp0R92PwaNullRegressionTest.kt" -include-runtime -d "%TEMP%\taskbar-touch-r92-pwa-regression.jar"
if errorlevel 1 exit /b 1
java -jar "%TEMP%\taskbar-touch-r92-pwa-regression.jar"
if errorlevel 1 exit /b 1

rem R9.3 : identité PWA par AUMID, groupes séparés, pas de PWA fantôme.
kotlinc "%S%\AppIdentity.kt" "%S%\TaskbarLogic.kt" "%S%\ScreenTargetLayout.kt" "%~dp0R93PwaIdentitySafetyTest.kt" -include-runtime -d "%TEMP%\taskbar-touch-r93-pwa-regression.jar"
if errorlevel 1 exit /b 1
java -jar "%TEMP%\taskbar-touch-r93-pwa-regression.jar"
if errorlevel 1 exit /b 1

rem R9.4 : onglets favoris sur le téléphone, jamais détachés de leur fenêtre parente.
kotlinc "%S%\AppIdentity.kt" "%S%\TaskbarLogic.kt" "%S%\TaskbarActionPolicy.kt" "%S%\WindowActionPlanner.kt" "%S%\ScreenTargetLayout.kt" "%~dp0R94PinnedTabTest.kt" -include-runtime -d "%TEMP%\taskbar-touch-r94-pinned-tabs.jar"
if errorlevel 1 exit /b 1
java -jar "%TEMP%\taskbar-touch-r94-pinned-tabs.jar"
if errorlevel 1 exit /b 1

rem R9.7 : aucune variation de hauteur ou de tri quand le focus change.
kotlinc "%S%\AppIdentity.kt" "%S%\TaskbarLogic.kt" "%S%\TaskbarActionPolicy.kt" "%S%\ScreenTargetLayout.kt" "%~dp0R97StableRowsTest.kt" -include-runtime -d "%TEMP%\taskbar-touch-r97.jar"
if errorlevel 1 exit /b 1
java -jar "%TEMP%\taskbar-touch-r97.jar"
if errorlevel 1 exit /b 1

rem R9.8 : groupe complet, onglets favoris et fermeture confirmée dans l'UI.
kotlinc "%S%\AppIdentity.kt" "%S%\TaskbarLogic.kt" "%S%\ScreenTargetLayout.kt" "%~dp0R98GroupClosingTest.kt" -include-runtime -d "%TEMP%\taskbar-touch-r98-group.jar"
if errorlevel 1 exit /b 1
java -jar "%TEMP%\taskbar-touch-r98-group.jar"
if errorlevel 1 exit /b 1
