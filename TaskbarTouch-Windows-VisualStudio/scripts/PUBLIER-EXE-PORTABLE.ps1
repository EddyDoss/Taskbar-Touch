#Requires -Version 5.1
$ErrorActionPreference = 'Stop'
Set-StrictMode -Version Latest
$root = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
$project = Join-Path $root 'src\TaskbarTouch.Agent\TaskbarTouch.Agent.csproj'
$out = Join-Path $root 'SORTIE'
$stage = Join-Path $root ('SORTIE-TEMP-' + [Guid]::NewGuid().ToString('N'))
$backup = Join-Path $root ('SORTIE-PRECEDENTE-' + [Guid]::NewGuid().ToString('N'))
if (!(Test-Path $project)) { throw "Projet absent : $project" }
if (!(Get-Command dotnet -ErrorAction SilentlyContinue)) { throw 'SDK dotnet 8 introuvable' }
$repair = Join-Path $root 'REPARER-COMPILATION-WINDOWS-HF2.ps1'
if (!(Test-Path -LiteralPath $repair)) { throw "Controle HF2 absent : $repair" }
Write-Host ('[HF2] Projet cible : ' + $project) -ForegroundColor Cyan
& powershell.exe -NoProfile -ExecutionPolicy Bypass -File $repair -ProjectRoot $root -CheckOnly -VerifyCompileInputs
if ($LASTEXITCODE -ne 0) { throw 'Controle des sources en echec. Executer CORRIGER-WINDOWS-HF2.cmd dans ce depot avant de publier.' }
Write-Host '=== R10.2-HF2 : publication autonome win-x64, un EXE ===' -ForegroundColor Cyan
New-Item -ItemType Directory $stage | Out-Null
try {
  & dotnet restore $project --runtime win-x64 --verbosity minimal
  if ($LASTEXITCODE -ne 0) { throw "Restauration echouee (code $LASTEXITCODE)" }
  & dotnet publish $project -c Release -f net8.0-windows -r win-x64 --no-restore --self-contained true `
    -p:PublishSingleFile=true -p:PublishTrimmed=false -p:IncludeNativeLibrariesForSelfExtract=true `
    -p:DebugSymbols=false -p:DebugType=None -p:EnableCompressionInSingleFile=true `
    -o $stage --verbosity minimal
  if ($LASTEXITCODE -ne 0) { throw "Compilation echouee (code $LASTEXITCODE) ; ancienne SORTIE conservee" }
  $produced = @(Get-ChildItem -LiteralPath $stage -Filter '*.exe' -File)
  if ($produced.Count -ne 1 -or $produced[0].Name -ne 'TaskbarTouch.Agent.exe') {
    throw 'Sortie invalide : un seul TaskbarTouch.Agent.exe est attendu'
  }
  # Aucun arret force de processus. En cas de verrou, quitter le tray puis relancer.
  if (Test-Path $out) { Move-Item -LiteralPath $out -Destination $backup }
  try { Move-Item -LiteralPath $stage -Destination $out }
  catch {
    if ((Test-Path $backup) -and !(Test-Path $out)) { Move-Item -LiteralPath $backup -Destination $out }
    throw
  }
  Write-Host ('OK : ' + (Join-Path $out 'TaskbarTouch.Agent.exe')) -ForegroundColor Green
  if (Test-Path $backup) { Write-Host ('Ancienne publication conservee pour retour arriere : ' + $backup) }
  Write-Host 'Lancer uniquement le nouvel Agent.exe. HF2 ne demande aucune nouvelle mise a jour Android/extension par rapport a HF1.'
} finally {
  if (Test-Path $stage) { Remove-Item -LiteralPath $stage -Recurse -Force }
}
