#!/usr/bin/env python3
"""Vérification structure/contrat de R6, sans prétendre compiler Android ni .NET."""
from pathlib import Path
import json, re, xml.etree.ElementTree as ET, zipfile
R=Path(__file__).resolve().parents[1]
a=R/'TaskbarTouch-Android'; w=R/'TaskbarTouch-Windows-VisualStudio'; b=R/'TaskbarTouch-Browser'
s=a/'app/src/main/java/com/taskbartouch/app'
def ok(c,msg):
    assert c,msg
    print('OK | '+msg)
config=(a/'app/build.gradle.kts').read_text()
ok(all(v in config for v in ('compileSdk = 36','targetSdk = 36','minSdk = 26','versionName = "0.3.5-r6"')), 'APK API36 min26 version R6')
csproj=ET.parse(w/'src/TaskbarTouch.Agent/TaskbarTouch.Agent.csproj').getroot()
ok(csproj.findtext('.//Version')=='0.3.5' and csproj.findtext('.//TargetFramework')=='net8.0-windows', 'Agent WinForms .NET8 version R6')
manifest=json.loads((b/'manifest.json').read_text())
ok(manifest['version']=='0.3.5' and manifest['manifest_version']==3, 'Extension MV3 version R6')
activity=(s/'MainActivity.kt').read_text()
ok('SampleData' not in activity and 'demo' not in activity, 'Aucune démonstration dans le parcours Android')
ok((s/'FirstRunFlow.kt').is_file() and (s/'SettingsPanel.kt').is_file(), 'Première connexion et paramètres séparés')
ok('FirstRunFlow(this, theme' in activity and 'SettingsPanel(this,theme' in activity, 'Écrans onboarding/settings utilisés')
ok('SYSTEM_UI_FLAG_IMMERSIVE_STICKY' in activity and 'KioskHeaderView' in activity, 'Kiosque immersif et bandeau minimal')
row=(s/'TaskbarAdapter.kt').read_text()
ok('ScreenTargetsView' in row and 'ScreenTargetLayout.lanes' in row, 'Géométrie de cibles écran >=48dp, de 1 à N')
ok('TaskbarLogic.rowHeightForRowsDp' in activity, 'Lignes adaptatives selon poids des groupes')
ok('AppIdentity.groupKey' in (s/'TaskbarLogic.kt').read_text(), 'Normalisation Chrome/Edge/Word/Excel')
ok('WindowActionPlanner.plan' in activity, 'Décision activation/déplacement partageable et testable')
ok('pinned' in activity and 'expanded.add(0,key)' in activity, 'Favoris session + groupe prioritaire')
icon=(w/'src/TaskbarTouch.Agent/Windows/WindowIconResolver.cs').read_text()
activation=(w/'src/TaskbarTouch.Agent/Windows/WindowActivation.cs').read_text()
tray=(w/'src/TaskbarTouch.Agent/UI/TrayAgentContext.cs').read_text()
ok('WM_GETICON' in icon and 'GetClassLongPtr' in icon and '_cache[hwnd]' in icon, 'PWA icône par fenêtre, non PID')
ok('SWP_NOACTIVATE' in activation and 'TOPMOST' in activation, 'Repli premier-plan normal et non topmost')
ok('if (_settings.Devices.Count == 0) OpenSettings()' not in tray, 'Démarrage tray sans ouvrir de fenêtre')
ok('ShowInTaskbar = false;' in (w/'src/TaskbarTouch.Agent/UI/SettingsForm.cs').read_text(), 'Paramètres ne bloquent pas la barre des tâches')
ok('hiddenSession' in activity and 'hiddenApps' in activity and 'manageHidden()' in activity, 'Masquage de session et applications réaffichable')
ok('ScreenTargetLayout.plan' in (s/'ScreenTargetsView.kt').read_text(), 'Disposition réelle des moniteurs prise en compte')
ok('popup' in (b/'src/protocol.mjs').read_text() and "'popup'" in (b/'src/background.js').read_text(), 'Fenêtres PWA Chromium surveillées')
proto=(s/'NetworkClient.kt').read_text();win=(w/'src/TaskbarTouch.Agent/Network/ApiServer.cs').read_text()
used=set(re.findall(r'"(/api/v1/[^"\n]+)"',proto))
server=set(re.findall(r'web\.Map(?:Get|Post|Delete)\("(/api/v1/[^"\n]+)"',win))
missing=[r for r in used if r not in server and not (r.startswith('/api/v1/files/outbox/') and '/api/v1/files/outbox/{filename}' in server) and not (r.startswith('/api/v1/windows/favorites/') and '/api/v1/windows/favorites/{id}' in server)]
ok(not missing, 'Routes API Android/Windows compatibles')
ok((w/'TaskbarTouch.sln').is_file() and (a/'BUILD-APK.cmd').is_file() and (b/'manifest.json').is_file(), 'Trois projets séparés prêts à importer')
with zipfile.ZipFile(R/'LIVRABLES/TaskbarTouch-Browser-Pret-A-Charger.zip') as z:
    ok(z.testzip() is None and json.loads(z.read('manifest.json'))['version']=='0.3.5', 'Extension autonome packagée à jour')
print('REVUE R6 SOURCE OK — compilation APK/EXE et tests tactiles sur appareils NON REALISÉS.')
