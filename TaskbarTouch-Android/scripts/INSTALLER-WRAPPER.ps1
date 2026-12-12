#Requires -Version 5.1
# Official Gradle Wrapper v8.11.1 bootstrap. Verified against gradle.org/release-checksums/.
# Uses pinned Gradle v8.11.1 sources; SHA-256 verification is mandatory.
# Do NOT disable the SHA-256 verification or replace with an untrusted wrapper JAR.
$ErrorActionPreference = 'Stop'
$ProgressPreference = 'SilentlyContinue'
$Root = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
$JarPath = Join-Path $Root 'gradle\wrapper\gradle-wrapper.jar'
$JarDir = Split-Path $JarPath -Parent
$ExpectedSha256 = '2db75c40782f5e8ba1fc278a5574bab070adccb2d21ca5a6e5ed840888448046'

function Test-AuthenticWrapper([string] $FilePath) {
    if (-not (Test-Path -LiteralPath $FilePath -PathType Leaf)) { return $false }
    $Hash = (Get-FileHash -LiteralPath $FilePath -Algorithm SHA256).Hash.ToLowerInvariant()
    return $Hash -eq $ExpectedSha256
}

if (Test-AuthenticWrapper $JarPath) {
    Write-Host 'Gradle Wrapper 8.11.1 deja present, SHA-256 conforme.' -ForegroundColor Green
    return
}

if (Test-Path -LiteralPath $JarPath) {
    Write-Warning 'Ancien gradle-wrapper.jar invalide : suppression avant nouveau telechargement.'
    Remove-Item -LiteralPath $JarPath -Force
}

New-Item -ItemType Directory -Path $JarDir -Force | Out-Null
[Net.ServicePointManager]::SecurityProtocol = [Net.ServicePointManager]::SecurityProtocol -bor [Net.SecurityProtocolType]::Tls12
$Urls = @(
    'https://raw.githubusercontent.com/gradle/gradle/v8.11.1/gradle/wrapper/gradle-wrapper.jar',
    'https://services.gradle.org/distributions/gradle-8.11.1-wrapper.jar'
)
$Issues = @()
$Downloaded = $false
foreach ($Url in $Urls) {
    $TempPath = Join-Path $JarDir ('gradle-wrapper-' + [guid]::NewGuid().ToString('N') + '.tmp')
    try {
        Write-Host ('Telechargement du Gradle Wrapper 8.11.1 depuis : ' + $Url)
        Invoke-WebRequest -Uri $Url -OutFile $TempPath -UseBasicParsing -TimeoutSec 90 -MaximumRedirection 10
        if (-not (Test-AuthenticWrapper $TempPath)) {
            throw 'Empreinte SHA-256 incorrecte (reponse HTML/erreur/proxy ou fichier altere).'
        }
        Move-Item -LiteralPath $TempPath -Destination $JarPath -Force
        $Downloaded = $true
        break
    } catch {
        $Issues += ($Url + ' => ' + $_.Exception.Message)
        Write-Warning ('Source indisponible : ' + $_.Exception.Message)
    } finally {
        if (Test-Path -LiteralPath $TempPath) { Remove-Item -LiteralPath $TempPath -Force }
    }
}

if (-not $Downloaded -or -not (Test-AuthenticWrapper $JarPath)) {
    $Manual = 'https://github.com/gradle/gradle/blob/v8.11.1/gradle/wrapper/gradle-wrapper.jar'
    throw ("Telechargement Gradle Wrapper impossible.`n" +
           ($Issues -join "`n") + "`n" +
           "Solution manuelle : ouvrir $Manual ; cliquer sur Download raw file ; " +
           "enregistrer sous gradle\wrapper\gradle-wrapper.jar puis relancer BUILD-APK.cmd. " +
           "Le SHA-256 sera toujours verifie.")
}
Write-Host 'Gradle Wrapper 8.11.1 officiel telecharge et verifie (SHA-256 OK).' -ForegroundColor Green
