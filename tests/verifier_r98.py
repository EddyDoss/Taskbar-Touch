#!/usr/bin/env python3
from pathlib import Path
from hashlib import sha256
P=Path(__file__).resolve().parents[1]
W=P/'TaskbarTouch-Windows-VisualStudio/src/TaskbarTouch.Agent'
A=P/'TaskbarTouch-Android/app/src/main/java/com/taskbartouch/app'
B=P/'TaskbarTouch-Browser'

def test(ok, name):
    assert ok, name
    print('PASS', name)

r=(W/'Browser/BrowserHostRegistration.cs').read_text(encoding='utf-8')
u=(W/'UI/SettingsForm.cs').read_text(encoding='utf-8')
t=(W/'UI/TrayAgentContext.cs').read_text(encoding='utf-8')
main=(A/'MainActivity.kt').read_text(encoding='utf-8')
logic=(A/'TaskbarLogic.kt').read_text(encoding='utf-8')
adapter=(A/'TaskbarAdapter.kt').read_text(encoding='utf-8')
favicon=(B/'src/favicon.mjs').read_text(encoding='utf-8')
bg=(B/'src/background.js').read_text(encoding='utf-8')

test('RegisterManual(string chromeId, string edgeId)' in r and 'ManualChromeId' in r and 'ManualEdgeId' in r,
     'association manuelle disponible pour Chrome et Edge')
test('!IsId(chrome)' in r and '!IsId(edge)' in r and 'allowed_origins' in r,
     'seuls IDs complets explicitement autorisés sont enregistrés')
test('ManualIdsForOrigins()' in r and 'PreviousRegisteredIds()' in r and 'DiscoverInstalledExtensionIds()' in r,
     'le scan automatique conserve les autorisations manuelles et précédentes')
test('File.Move(temp, ManualFile, true)' in r and 'WriteHostRegistration' in r,
     'IDs persistés et manifeste réparé avec le même EXE')
test('BrowserHostRegistration.Unregister()' not in t,
     'Quitter le tray ne révoque plus le pont Native Messaging')
test('_chromeExtensionId' in u and '_edgeExtensionId' in u and 'RegisterManual(chrome, edge)' in u,
     'champs d’association manuelle visibles dans l’agent')
test('override fun closeGroup(key: String)' in main and '.setPositiveButton("Fermer ${targets.size} élément(s)")' in main,
     'fermeture de groupe avec confirmation explicite')
test('NetworkClient.closeTab(p, window.id)' in main and 'NetworkClient.closeWindow(p, window.id)' in main,
     'les onglets et fenêtres suivent leurs commandes de fermeture existantes')
test('fun groupMembers(windows: List<TaskWindow>, key: String)' in logic and 'distinctBy { it.id }' in logic,
     'sélection des membres du groupe sans doublons')
test('fun closeGroup(key: String)' in adapter and 'callback.closeGroup(row.groupKey!!)' in adapter,
     'glissement sur l’en-tête ouvre la confirmation, pas de fermeture aveugle')
test('notify(); // Premier favicon visible' in favicon and 'scheduleSnapshot(180)' in bg,
     'premiers favicons transmis sans attendre tous les autres')
test('TrustedFaviconR98Sha256' in r and sha256((B/'src/favicon.mjs').read_bytes()).hexdigest().upper() in r,
     'signature favicon R9.8 à jour')
test('TrustedBackgroundR98Sha256' in r and sha256((B/'src/background.js').read_bytes()).hexdigest().upper() in r,
     'signature background R9.8 à jour')
test('versionCode = 17' in (P/'TaskbarTouch-Android/app/build.gradle.kts').read_text(encoding='utf-8') and
     '<Version>0.3.14</Version>' in (W/'TaskbarTouch.Agent.csproj').read_text(encoding='utf-8'),
     'versions Android / Agent incrémentées')
print('R9.8 STATIC CHECK PASS — builds Windows et Android restent à effectuer sur PC')
