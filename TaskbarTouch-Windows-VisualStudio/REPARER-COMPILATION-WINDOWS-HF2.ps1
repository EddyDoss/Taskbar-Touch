#Requires -Version 5.1
[CmdletBinding()]
param(
    [string]$ProjectRoot,
    [switch]$CheckOnly,
    [switch]$VerifyCompileInputs,
    [switch]$Build
)
$ErrorActionPreference = 'Stop'
Set-StrictMode -Version Latest

function Find-AgentProject([string]$Location) {
    $resolved = (Resolve-Path -LiteralPath $Location).ProviderPath
    if (Test-Path -LiteralPath $resolved -PathType Leaf) {
        if ([IO.Path]::GetFileName($resolved) -ne 'TaskbarTouch.Agent.csproj') {
            throw 'Le fichier choisi doit etre TaskbarTouch.Agent.csproj.'
        }
        return $resolved
    }
    $found = @()
    foreach ($relative in @(
        'src\TaskbarTouch.Agent\TaskbarTouch.Agent.csproj',
        'TaskbarTouch-Windows-VisualStudio\src\TaskbarTouch.Agent\TaskbarTouch.Agent.csproj',
        'TaskbarTouch.Agent.csproj'
    )) {
        $candidate = Join-Path $resolved $relative
        if (Test-Path -LiteralPath $candidate -PathType Leaf) {
            $found += (Resolve-Path -LiteralPath $candidate).ProviderPath
        }
    }
    if ($found.Count -ne 1) {
        throw 'Projet absent ou ambigu. Donner le chemin complet du fichier TaskbarTouch.Agent.csproj compile.'
    }
    return $found[0]
}

function Read-ProjectXml([string]$Path) {
    $doc = New-Object System.Xml.XmlDocument
    $doc.PreserveWhitespace = $true
    $doc.XmlResolver = $null
    $doc.Load($Path)
    if ($doc.DocumentElement.Name -ne 'Project' -or $doc.DocumentElement.NamespaceURI -ne '') {
        throw 'Format de projet non reconnu. Aucun remplacement global du projet ne sera fait.'
    }
    return ,$doc
}

function Add-Hf2Guards([System.Xml.XmlDocument]$Doc) {
    $rootNode = $Doc.DocumentElement
    $early = $Doc.SelectSingleNode('/Project/ItemGroup/Compile[@Remove="Remote\TrayAccess.cs"]')
    if ($null -eq $early) {
        $group = $Doc.CreateElement('ItemGroup')
        $item = $Doc.CreateElement('Compile')
        $item.SetAttribute('Remove', 'Remote\TrayAccess.cs')
        [void]$group.AppendChild($item)
        [void]$rootNode.AppendChild($group)
    }
    # Normalize the dedicated guard only. Leave all other project settings intact.
    foreach ($old in @($Doc.SelectNodes('/Project/Target[@Name="TaskbarTouchRetiredTrayGuardHF2"]'))) {
        [void]$rootNode.RemoveChild($old)
    }
    $target = $Doc.CreateElement('Target')
    $target.SetAttribute('Name', 'TaskbarTouchRetiredTrayGuardHF2')
    $target.SetAttribute('BeforeTargets', 'CoreCompile')
    $group = $Doc.CreateElement('ItemGroup')
    $item = $Doc.CreateElement('Compile')
    $item.SetAttribute('Remove', '@(Compile)')
    $item.SetAttribute('Condition', "'%(Compile.Filename)%(Compile.Extension)' == 'TrayAccess.cs'")
    [void]$group.AppendChild($item)
    [void]$target.AppendChild($group)
    $message = $Doc.CreateElement('Message')
    $message.SetAttribute('Importance', 'high')
    $message.SetAttribute('Text', '[HF2] Projet compile : $(MSBuildProjectFullPath). Le module distant TrayAccess.cs est exclu.')
    [void]$target.AppendChild($message)
    [void]$rootNode.AppendChild($target)
}

function Assert-Hf2Sources([string]$Project, [string]$Visuals, [string]$Adaptive) {
    $source = [IO.File]::ReadAllText($Visuals)
    $good = [regex]::Matches($source, '(?m)^\s*internal\s+class\s+GlassCard\s*:\s*Panel\b')
    if ($good.Count -ne 1 -or $source -match '(?m)^\s*internal\s+sealed\s+class\s+GlassCard\b') {
        throw "GlassCard reste incompatible avec StackCard : $Visuals"
    }
    if ([IO.File]::ReadAllText($Adaptive) -notmatch '\bclass\s+StackCard\s*:\s*GlassCard\b') {
        throw "StackCard attendu introuvable : $Adaptive"
    }
    $doc = Read-ProjectXml $Project
    if ($null -eq $doc.SelectSingleNode('/Project/ItemGroup/Compile[@Remove="Remote\TrayAccess.cs"]')) {
        throw 'Exclusion initiale de TrayAccess absente du projet choisi.'
    }
    if ($null -eq $doc.SelectSingleNode('/Project/Target[@Name="TaskbarTouchRetiredTrayGuardHF2"][@BeforeTargets="CoreCompile"]/ItemGroup/Compile[@Remove="@(Compile)"]')) {
        throw 'Garde HF2 avant compilation absente. Executer le reparateur sans -CheckOnly.'
    }
}

function Check-CompileInputs([string]$Project, [string]$Visuals, [string]$Adaptive, [string]$Root) {
    if (-not (Get-Command dotnet -ErrorAction SilentlyContinue)) {
        throw 'SDK .NET absent : verification MSBuild non executee. Les controles de texte ne sont pas une compilation.'
    }
    $log = Join-Path $Root 'HF2-SOURCES-MSBUILD.log'
    $savedErrorAction = $ErrorActionPreference
    $ErrorActionPreference = 'Continue'
    try {
        # Invoke our guard in MSBuild itself. No C# compilation or application start here.
        $result = @(& dotnet msbuild $Project -nologo -verbosity:quiet `
            -target:TaskbarTouchRetiredTrayGuardHF2 -getItem:Compile `
            -p:Configuration=Release -p:RuntimeIdentifier=win-x64 2>&1)
        $resultCode = $LASTEXITCODE
    } finally { $ErrorActionPreference = $savedErrorAction }
    $raw = ($result | ForEach-Object { $_.ToString() }) -join [Environment]::NewLine
    [IO.File]::WriteAllText($log, $raw, (New-Object System.Text.UTF8Encoding($true)))
    if ($resultCode -ne 0) { throw "MSBuild ne peut pas evaluer les sources (code $resultCode). Journal : $log" }
    $first = $raw.IndexOf('{')
    $last = $raw.LastIndexOf('}')
    if ($first -lt 0 -or $last -lt $first) { throw "Sortie JSON de MSBuild absente. Journal : $log" }
    $data = ConvertFrom-Json -InputObject ($raw.Substring($first, $last - $first + 1))
    $items = @($data.Items.Compile)
    $paths = @($items | ForEach-Object { [string]$_.FullPath })
    if (@($paths | Where-Object { [IO.Path]::GetFileName($_) -ieq 'TrayAccess.cs' }).Count -gt 0) {
        throw 'TrayAccess.cs est encore dans la liste Compile evaluee. Compilation refusee.'
    }
    foreach ($expected in @($Visuals, $Adaptive)) {
        if (@($paths | Where-Object { [string]::Equals($_, $expected, [StringComparison]::OrdinalIgnoreCase) }).Count -ne 1) {
            throw "Mauvais fichier UI ou inclusion manquante/dupliquee : $expected . Journal : $log"
        }
    }
    $glassDefinitions = @()
    foreach ($path in $paths) {
        if (Test-Path -LiteralPath $path -PathType Leaf) {
            $body = [IO.File]::ReadAllText($path)
            if ($body -match '(?m)^\s*(?:internal|public)\s+(?:sealed\s+)?class\s+GlassCard\b') {
                $glassDefinitions += $path
            }
        }
    }
    if ($glassDefinitions.Count -ne 1) { throw "Plusieurs definitions GlassCard, ou aucune. Verifier : $log" }
    Write-Host ('[OK MSBUILD] '+$items.Count+' sources evaluees ; aucun TrayAccess.cs ; bons fichiers UI.') -ForegroundColor Green
    Write-Host ('Journal des chemins compiles : '+$log)
}

try {
    if ([string]::IsNullOrWhiteSpace($ProjectRoot)) {
        $suggested = Join-Path $env:USERPROFILE 'source\repos\TaskbarTouch\src\TaskbarTouch.Agent\TaskbarTouch.Agent.csproj'
        $answer = Read-Host ("Projet compile, dossier ou .csproj (Entree = $suggested)")
        $ProjectRoot = if ([string]::IsNullOrWhiteSpace($answer)) { $suggested } else { $answer }
    }
    $project = Find-AgentProject ($ProjectRoot.Trim().Trim('"'))
    $projectDir = Split-Path -Parent $project
    $windowsRoot = Split-Path -Parent (Split-Path -Parent $projectDir)
    $visuals = Join-Path $projectDir 'UI\AgentVisuals.cs'
    $adaptive = Join-Path $projectDir 'UI\AdaptiveStackPanel.cs'
    $retired = Join-Path $projectDir 'Remote\TrayAccess.cs'
    $api = Join-Path $projectDir 'Network\ApiServer.R10.cs'
    Write-Host ('[CIBLE] '+$project) -ForegroundColor Cyan
    foreach ($required in @($visuals, $adaptive, $api)) {
        if (-not (Test-Path -LiteralPath $required -PathType Leaf)) { throw "Source attendue absente : $required" }
    }
    $doc = Read-ProjectXml $project
    $v = $doc.SelectSingleNode('/Project/PropertyGroup/Version')
    if ($null -eq $v -or $v.InnerText -notin @('0.4.2','0.4.2.1')) {
        throw 'Reparation reservee aux sources R10.2/HF1. Aucun changement sur une autre version.'
    }
    if ([IO.File]::ReadAllText($api) -notmatch '/api/v1/remote/power/prepare') {
        throw 'Routes R10.2 non reconnues. Utiliser le projet complet HF2 dans un dossier neuf.'
    }
    if (-not $CheckOnly) {
        $text = [IO.File]::ReadAllText($visuals)
        $pattern = '(?m)^(?<indent>\s*)internal\s+(?:sealed\s+)?class\s+GlassCard\s*:\s*Panel\b'
        if ([regex]::Matches($text, $pattern).Count -ne 1) {
            throw 'Declaration GlassCard absente ou ambigue : pas de remplacement hasardeux.'
        }
        if ([IO.File]::ReadAllText($adaptive) -notmatch '\bclass\s+StackCard\s*:\s*GlassCard\b') {
            throw 'Structure StackCard non reconnue. Aucun fichier modifie.'
        }
        $newText = [regex]::Replace($text, $pattern, '${indent}internal class GlassCard : Panel')
        Add-Hf2Guards $doc
        $safeBackupRoot = Join-Path ([Environment]::GetFolderPath('LocalApplicationData')) 'TaskbarTouch-Build-Backups'
        $backup = Join-Path $safeBackupRoot ('HF2-'+(Get-Date -Format 'yyyyMMdd-HHmmss')+'-'+[Guid]::NewGuid().ToString('N').Substring(0,8))
        [void][IO.Directory]::CreateDirectory($backup)
        # Backups are outside the checkout AND have non-.cs extensions: they cannot be compiled accidentally.
        [IO.File]::WriteAllBytes((Join-Path $backup 'AgentVisuals.cs.bak'), [IO.File]::ReadAllBytes($visuals))
        [IO.File]::WriteAllBytes((Join-Path $backup 'TaskbarTouch.Agent.csproj.bak'), [IO.File]::ReadAllBytes($project))
        $hadRetired = Test-Path -LiteralPath $retired -PathType Leaf
        if ($hadRetired) { [IO.File]::Copy($retired, (Join-Path $backup 'TrayAccess.cs.retired')) }
        $record = [ordered]@{ Project=$project; Visuals=$visuals; RetiredSource=$retired; HadRetiredSource=$hadRetired }
        $record | ConvertTo-Json | Set-Content -LiteralPath (Join-Path $backup 'emplacements.json') -Encoding UTF8
        try {
            if ($newText -ne $text) {
                [IO.File]::WriteAllText($visuals, $newText, (New-Object System.Text.UTF8Encoding($true)))
            }
            $doc.Save($project)
            # Remove only the retired remote-tray source, after saving it outside the project.
            if ($hadRetired) { [IO.File]::Delete($retired) }
            Assert-Hf2Sources $project $visuals $adaptive
        } catch {
            [IO.File]::WriteAllBytes($visuals, [IO.File]::ReadAllBytes((Join-Path $backup 'AgentVisuals.cs.bak')))
            [IO.File]::WriteAllBytes($project, [IO.File]::ReadAllBytes((Join-Path $backup 'TaskbarTouch.Agent.csproj.bak')))
            if ($hadRetired) { [IO.File]::Copy((Join-Path $backup 'TrayAccess.cs.retired'), $retired, $true) }
            throw
        }
        Write-Host ('[OK SOURCES] GlassCard heritable, TrayAccess exclu. Sauvegarde : '+$backup) -ForegroundColor Green
    } else {
        Assert-Hf2Sources $project $visuals $adaptive
        Write-Host '[OK SOURCES] Garde HF2 et declarations coherentes (pas encore un build).' -ForegroundColor Green
    }
    if ($VerifyCompileInputs -or $Build) { Check-CompileInputs $project $visuals $adaptive $windowsRoot }
    if ($Build) {
        $buildLog = Join-Path $windowsRoot 'HF2-COMPILATION-WINDOWS.log'
        Write-Host ('Compilation reelle du projet : '+$project) -ForegroundColor Cyan
        $savedErrorAction = $ErrorActionPreference
        $ErrorActionPreference = 'Continue'
        try {
            & dotnet build $project -c Release -f net8.0-windows -r win-x64 --verbosity minimal 2>&1 |
                Tee-Object -FilePath $buildLog
            $buildCode = $LASTEXITCODE
        } finally { $ErrorActionPreference = $savedErrorAction }
        if ($buildCode -ne 0) { throw "Compilation encore en echec (code $buildCode). Conserver le journal : $buildLog" }
        Write-Host '[OK BUILD] La compilation .NET vient de reussir sur ce poste. Aucun programme lance.' -ForegroundColor Green
        Write-Host 'Pour produire l EXE autonome : relancer PUBLIER-EXE-PORTABLE.cmd dans le MEME depot.'
    }
    Write-Host 'Aucun processus arrete. Aucun certificat, reglage Android ou extension modifie.'
    exit 0
} catch {
    Write-Host ('[ECHEC HF2] '+$_.Exception.Message) -ForegroundColor Red
    Write-Host 'Ne pas confondre une reparation de sources avec un build reussi.'
    exit 1
}
