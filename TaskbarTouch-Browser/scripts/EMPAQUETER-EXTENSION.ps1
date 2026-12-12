#Requires -Version 5.1
$ErrorActionPreference = 'Stop'
$root = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
$manifest = Join-Path $root 'manifest.json'
if (-not (Test-Path $manifest)) { throw 'manifest.json introuvable' }
$out = Join-Path $root 'SORTIE'
New-Item -ItemType Directory -Force -Path $out | Out-Null
$zip = Join-Path $out 'TaskbarTouch-Browser-Unpacked.zip'
if (Test-Path $zip) { Remove-Item $zip -Force }
# Manifest à la racine du ZIP, directement rechargeable après extraction.
$paths = @('manifest.json','assets','src','popup','_locales') | ForEach-Object { Join-Path $root $_ }
Compress-Archive -Path $paths -DestinationPath $zip -Force
Write-Host "Extension : $zip" -ForegroundColor Green
Write-Host 'Decompresser puis charger le dossier contenant manifest.json dans chrome://extensions / edge://extensions.'
