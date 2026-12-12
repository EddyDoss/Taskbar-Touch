#Requires -Version 5.1
$ErrorActionPreference = 'Stop'
$Root = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
$javaCandidates = @()
if ($env:JAVA_HOME) { $javaCandidates += (Join-Path $env:JAVA_HOME 'bin\java.exe') }
$javaCandidates += @(
    (Join-Path $env:ProgramFiles 'Android\Android Studio\jbr\bin\java.exe'),
    (Join-Path $env:LOCALAPPDATA 'Programs\Android Studio\jbr\bin\java.exe')
)
$exe = $javaCandidates | Where-Object { $_ -and (Test-Path $_) } | Select-Object -First 1
if (-not $exe) { $exe = (Get-Command java.exe -ErrorAction SilentlyContinue).Source }
if (-not $exe) { throw 'JDK introuvable. Installer Android Studio / JDK 17+.' }
$env:JAVA_HOME = (Resolve-Path (Join-Path (Split-Path $exe) '..')).Path
$env:PATH = (Join-Path $env:JAVA_HOME 'bin') + ';' + $env:PATH
Write-Host ('Java : ' + $exe)
$sdks = @($env:ANDROID_HOME, $env:ANDROID_SDK_ROOT, (Join-Path $env:LOCALAPPDATA 'Android\Sdk'))
$sdk = $sdks | Where-Object { $_ -and (Test-Path (Join-Path $_ 'platforms\android-36\android.jar')) } | Select-Object -First 1
if (-not $sdk) { throw 'API 36 introuvable : SDK Manager > Android 16 (API 36).' }
$env:ANDROID_HOME = $sdk
$env:ANDROID_SDK_ROOT = $sdk
Write-Host ('SDK Android API36 : ' + $sdk)
& (Join-Path $PSScriptRoot 'INSTALLER-WRAPPER.ps1')
Push-Location $Root
try {
    $log = Join-Path $Root 'BUILD-R10-COMPLET.log'
    Write-Host ('Compilation en cours. Journal integral : ' + $log)
    # CMD fusionne stdout/stderr sans transformer les erreurs natives en exceptions PowerShell.
    & $env:ComSpec /d /c 'gradlew.bat --no-daemon --console=plain --stacktrace :app:assembleDebug > "BUILD-R10-COMPLET.log" 2>&1'
    $buildExit = $LASTEXITCODE
    Get-Content -LiteralPath $log -Tail 100
    if ($buildExit -ne 0) { throw ('Gradle echoue (code ' + $buildExit + '). Envoyer le fichier : ' + $log) }
    $from = Join-Path $Root 'app\build\outputs\apk\debug\app-debug.apk'
    if (-not (Test-Path $from)) { throw 'APK compile introuvable.' }
    $out = Join-Path $Root 'SORTIE'
    New-Item -ItemType Directory -Force -Path $out | Out-Null
    $dest = Join-Path $out 'TaskbarTouch-debug.apk'
    Copy-Item -LiteralPath $from -Destination $dest -Force
    Write-Host ('APK : ' + $dest) -ForegroundColor Green
} finally { Pop-Location }
