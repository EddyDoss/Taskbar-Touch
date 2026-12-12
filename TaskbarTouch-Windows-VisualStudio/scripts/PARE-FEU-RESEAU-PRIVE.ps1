# À exécuter manuellement avec les autorisations adaptées, uniquement sur réseau privé.
# Les réseaux professionnels peuvent interdire ces règles ; demander accord IT.
$ErrorActionPreference = 'Stop'
if (-not ([Security.Principal.WindowsPrincipal][Security.Principal.WindowsIdentity]::GetCurrent()).IsInRole([Security.Principal.WindowsBuiltInRole]::Administrator)) {
    throw 'Ouvrir PowerShell en administrateur pour gérer le pare-feu.'
}
New-NetFirewallRule -DisplayName 'Taskbar Touch HTTPS (Private)' -Direction Inbound -Action Allow -Protocol TCP -LocalPort 18766 -Profile Private -ErrorAction Stop
New-NetFirewallRule -DisplayName 'Taskbar Touch découverte (Private)' -Direction Inbound -Action Allow -Protocol UDP -LocalPort 18767 -Profile Private -ErrorAction Stop
# UDP 5353 est utilisé par d'autres services ; ne pas ouvrir globalement sans validation.
Write-Host 'Règles installées pour profil Privé uniquement.'
