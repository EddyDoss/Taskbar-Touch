#Requires -Version 5.1
$ErrorActionPreference='Stop'
$root=Split-Path -Parent $PSScriptRoot
$exe=Join-Path $root 'SORTIE\TaskbarTouch.Agent.exe'
if (!(Test-Path -LiteralPath $exe)) { throw 'Publier le nouvel agent avant cette commande. Pour une ancienne version : menu pres de l horloge > Quitter.' }
$version=(Get-Item -LiteralPath $exe).VersionInfo.FileVersion
if (!$version -or [version]$version -lt [version]'0.4.2.1') { throw 'Cet EXE ne gere pas --quit. Utiliser le menu Quitter de l ancien agent.' }
$p=Start-Process -FilePath $exe -ArgumentList '--quit' -Wait -PassThru
if ($p.ExitCode -ne 0) { throw ('Demande d arret refusee, code '+$p.ExitCode) }
Write-Host 'Demande d arret envoyee a l agent HF1 de cette session. Aucun kill force.' -ForegroundColor Green
Write-Host 'L extension HF1 suspend ses relances. Pour reprendre : lancer l agent, puis Reconnecter au PC dans l extension.'
