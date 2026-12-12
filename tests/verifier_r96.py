#!/usr/bin/env python3
"""Tests statiques R9.6 (ne remplacent pas une compilation Windows/Android)."""
from pathlib import Path
from hashlib import sha256
from xml.etree import ElementTree as ET
from PIL import Image
import re

R = Path(__file__).resolve().parents[1]
A = R/'TaskbarTouch-Android/app/src/main/java/com/taskbartouch/app'
W = R/'TaskbarTouch-Windows-VisualStudio'
E = R/'TaskbarTouch-Browser'

def data(file): return file.read_text(encoding='utf-8')
def check(cond, label):
    assert cond, 'ECHEC : '+label
    print('OK  '+label)

AGENT = W/'src/TaskbarTouch.Agent'
HOST = W/'src/TaskbarTouch.BrowserHost'
check(AGENT.joinpath('TaskbarTouch.Agent.csproj').is_file() and HOST.joinpath('TaskbarTouch.BrowserHost.csproj').is_file(), 'Deux projets .NET distincts')
check('BrowserHost' in data(W/'TaskbarTouch.sln') and 'TaskbarTouch.BrowserHost.exe' in data(W/'scripts/PUBLIER-EXE-PORTABLE.ps1'), 'Solution et script de publication des deux EXE')
for proj in [AGENT/'TaskbarTouch.Agent.csproj', HOST/'TaskbarTouch.BrowserHost.csproj']:
    x=ET.parse(proj).getroot()
    check(x.findtext('.//TargetFramework') == 'net8.0-windows',f'Cible framework valide : {proj.name}')
    for e in x.findall('.//Compile'):
        path=proj.parent/str(e.attrib['Include']).replace('\\','/')
        check(path.exists(), f'Fichier lié présent: {path.name}')
check('new Mutex(true, "Local\\\\TaskbarTouch_Agent_V1"' in data(AGENT/'Program.cs'), 'Agent unique via mutex de session')
tray=data(AGENT/'UI/TrayAgentContext.cs')
check('Quitter complètement' in tray and 'BrowserHostRegistration.Unregister()' in tray and 'ExitThread()' in tray, 'Arrêt complet tray et pont')
check('Icon.ExtractAssociatedIcon' in tray and 'Icon.ExtractAssociatedIcon' in data(AGENT/'UI/SettingsForm.cs'), 'Même ICO utilisé en tray et fenêtre')
check('ShowInTaskbar = true' in data(AGENT/'UI/SettingsForm.cs'), 'Fenêtre Agent identifiable dans la taskbar Windows')
check('NativeHostProcess.Run()' in data(HOST/'Program.cs') and 'BrowserPipeName.Value' in data(AGENT/'Browser/NativeHostProcess.cs'), 'Pont navigateur sans tray et pipe partagé')
reg=data(AGENT/'Browser/BrowserHostRegistration.cs')
check('RefreshAutomatic' in reg and 'DiscoverInstalledExtensionIds' in reg and 'allowed_origins' in reg and 'ClearRegistrations()' in reg, 'Découverte et restrictions Native Messaging')
check('TaskbarTouch.BrowserHost.exe' in reg and 'TrustedFile(' in reg and 'SHA256.HashData(input)' in reg, 'Extension vérifiée par SHA256 ; chemin BrowserHost')
check('allowed_origins = ids.Select' in reg and '"*"' not in reg, 'Pas de wildcard dans les origines autorisées')
for filename,constname in [('protocol.mjs','TrustedProtocolSha256'),('background.js','TrustedBackgroundSha256'),('commands.mjs','TrustedCommandsSha256'),('favicon.mjs','TrustedFaviconSha256')]:
    h=sha256((E/'src'/filename).read_bytes()).hexdigest().upper()
    check(f'private const string {constname} = "{h}"' in reg, f'SHA256 officiel dans agent = extension : {filename}')
check('enregistrer l’ID' not in data(E/'popup/popup.js').lower() and 'extensionId' not in data(E/'popup/popup.html'), 'Popup extension sans saisie manuelle ID')

layout=data(A/'ScreenTargetLayout.kt')
check('ERGONOMIC_CELL_DP = 44' in layout and 'COMFORT_CELL_DP = 48' in layout, '44dp et 48dp cibles S8')
check('ScreenTargetLayout.ERGONOMIC_CELL_DP' in data(A/'TaskbarAdapter.kt') and 'callback.action(item, null' in data(A/'TaskbarAdapter.kt'), 'Clic sur ligne et numéros différenciés')
check('TaskbarActionPolicy.decide' in data(A/'MainActivity.kt') and 'favoriteScreenId' in data(A/'MainActivity.kt'), 'Routage sur écran favori préservé')
check('MonitorMapGeometry.layout' in data(A/'MonitorMapView.kt') and 'val scale = min(availableW / spanW, availableH / spanH)' in data(A/'MonitorMapGeometry.kt'), 'Plan réel centré sans déformer portrait')
check('rowSurfaceSelected' in data(A/'TaskbarAdapter.kt') and 'val rowSurface' in data(A/'UiStyle.kt') and 'tint(surfaceRaised, accent' in data(A/'UiStyle.kt'), 'Lignes translucides teintées par couleur active')
check('groupAutoCollapseMs = 10_000L' in data(A/'MainActivity.kt'), 'Repli de groupes à 10s inchangé')
check('versionCode = 15' in data(R/'TaskbarTouch-Android/app/build.gradle.kts') and '<Version>0.3.12</Version>' in data(AGENT/'TaskbarTouch.Agent.csproj'), 'Version R9.6 Android / Windows')
ico=AGENT/'Assets/TaskbarTouch.ico'
img=Image.open(ico)
check(img.format == 'ICO' and img.info.get('sizes') and (256,256) in img.info.get('sizes'), 'ICO Windows 16-256 multi tailles')
for size in [16,32,48,128]:
    img=Image.open(E/f'assets/icon-{size}.png')
    check(img.size==(size,size),f'Icône extension {size}px')
check((R/'docs/RECETTE/R9_6_AGENT_TOUCH_MAP.md').exists(), 'Recette d’installation et tests matériel fournie')
print('R9.6 SOURCE STATIC VALIDATION PASSED — binaires Windows/Android non compilés ici')
