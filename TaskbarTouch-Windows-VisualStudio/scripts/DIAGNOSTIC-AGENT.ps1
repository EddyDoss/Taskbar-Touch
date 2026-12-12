#Requires -Version 5.1
$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$out = Join-Path $root 'TaskbarTouch-Diagnostic-Agent.txt'
$lines = New-Object System.Collections.Generic.List[string]
$lines.Add('Taskbar Touch - diagnostic en lecture seule - ' + (Get-Date -Format s))
$lines.Add('Aucun processus arrete. Aucun reglage/registre modifie.')
$processes = @(Get-CimInstance Win32_Process -Filter "Name='TaskbarTouch.Agent.exe' OR Name='TaskbarTouch.BrowserHost.exe'")
foreach ($p in $processes) {
  $command = [string]$p.CommandLine
  $role = if ($command -match 'chrome-extension://|--native-host|--parent-window=') { 'Pont navigateur technique' } elseif ($command -match '--quit') { 'Demande d arret' } else { 'Agent interactif (a confirmer si ligne de commande inaccessible)' }
  $lines.Add('')
  $lines.Add(('PID {0}, parent {1}, role: {2}' -f $p.ProcessId, $p.ParentProcessId, $role))
  $lines.Add('Chemin: ' + [string]$p.ExecutablePath)
  $lines.Add('Commande: ' + $command)
  if ($p.ExecutablePath -and (Test-Path -LiteralPath $p.ExecutablePath)) {
    $lines.Add('Version fichier: ' + (Get-Item -LiteralPath $p.ExecutablePath).VersionInfo.FileVersion)
  }
}
if ($processes.Count -eq 0) { $lines.Add('Aucun processus Taskbar Touch actif.') }
foreach ($view in @([Microsoft.Win32.RegistryView]::Registry32,[Microsoft.Win32.RegistryView]::Registry64)) {
  $base = [Microsoft.Win32.RegistryKey]::OpenBaseKey([Microsoft.Win32.RegistryHive]::CurrentUser,$view)
  try {
    foreach ($browser in @('Google\Chrome','Microsoft\Edge')) {
      $key = $base.OpenSubKey('Software\' + $browser + '\NativeMessagingHosts\com.taskbartouch.bridge')
      try {
        $manifest = if ($key) { [string]$key.GetValue('') } else { '' }
        $lines.Add(('Enregistrement {0} {1}: {2}' -f $view,$browser,$manifest))
        if ($manifest -and (Test-Path -LiteralPath $manifest)) {
          try { $json=Get-Content -LiteralPath $manifest -Raw | ConvertFrom-Json; $lines.Add('EXE du pont: ' + [string]$json.path) }
          catch { $lines.Add('Manifeste illisible: ' + $_.Exception.Message) }
        }
      } finally { if ($key) { $key.Dispose() } }
    }
  } finally { $base.Dispose() }
}
$lines | Set-Content -LiteralPath $out -Encoding UTF8
$lines | ForEach-Object { Write-Host $_ }
Write-Host ('Diagnostic : ' + $out) -ForegroundColor Cyan
Write-Host 'Ce fichier contient des chemins locaux et des ID techniques. Relisez-le avant de le partager.'
