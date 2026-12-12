#!/usr/bin/env python3
"""Guards for R9.9 source/contract integrity only, NOT compilation or hardware tests."""
import base64
import hashlib
import json
import re
from pathlib import Path
import xml.etree.ElementTree as ET
R=Path(__file__).resolve().parents[1]
A=R/'TaskbarTouch-Android/app/src/main/java/com/taskbartouch/app'
W=R/'TaskbarTouch-Windows-VisualStudio/src/TaskbarTouch.Agent'
B=R/'TaskbarTouch-Browser'
def read(p): return p.read_text(encoding='utf-8-sig')
def check(ok, label):
    if not ok: raise AssertionError(label)
    print('OK STATIQUE : '+label)
manifest=json.loads(read(B/'manifest.json'))
public_key=base64.b64decode(manifest['key'], validate=True)
ext_id=''.join(chr(ord('a')+int(n,16)) for n in hashlib.sha256(public_key).hexdigest()[:32])
release=json.loads(read(R/'release.json'))
check(ext_id == release['browser']['development_id'], 'ID derivable de la cle publique')
bundled=read(W/'Browser/BundledExtension.cs')
check(manifest['key'] in bundled and ext_id in bundled, 'Agent et extension partagent exactement l identite developpement')
check('PRIVATE KEY' not in bundled and 'BEGIN PRIVATE KEY' not in read(B/'manifest.json'), 'Aucune cle privee dans le manifeste ou la classe identite')
check(manifest['version']==release['browser']['version'], 'Version browser coherente')
reg=read(W/'Browser/BrowserHostRegistration.cs')
check('RegistryView.Registry32' in reg and 'RegistryView.Registry64' in reg, 'Vues registre 32/64 prises en compte')
check('ManualIdsForOrigins()' in reg and 'PreviousRegisteredIds()' in reg and 'BundledExtension.Id' in reg, 'IDs manuels conserves avec bootstrap stable')
check('Secure Preferences' in reg and 'Path.GetDirectoryName(file)!' in reg, 'Secours profils et chemins relatifs corriges')
check('association-disabled.flag' in reg and 'IsAuthorizedOrigin' in reg, 'Revoke persistant et verification de l origin')
check('chrome-extension://*/' not in reg, 'Aucun wildcard Native Messaging')
program=read(W/'Program.cs')
check(program.index('NativeHostProcess.Run') < program.index('new Mutex'), 'Mode host traite avant le singleton GUI')
tray=read(W/'UI/TrayAgentContext.cs')
check('BrowserHostRegistration.Unregister(' not in tray and '_ui.Stop()' in tray, 'Quitter ne revoque pas et annule les actions STA en attente')
api=read(W/'Network/ApiServer.cs')
check(api.count('ConfigureAwait(false)')>=2, 'Arret HTTP hors contexte UI (garde de structure)')
check(all(r in api for r in ['/api/v1/state','/api/v1/windows/touch','/api/v1/tabs/touch']), 'Routes R9.9 presentes')
wm=read(W/'Windows/WindowManager.cs')
actions=wm[wm.index('public WindowResult Touch'):]
check('ReadWindows();' not in actions, 'Pas de scan icones/raccourcis sur le chemin des actions')
check('GetForegroundWindow() == hwnd.Value' in actions and 'registration.ProcessId == pid' in wm, 'Etat natif et PID relus')
pwa=read(W/'Windows/WindowAppIdentityResolver.cs')
check(all(x in pwa for x in ['PropertyStringSafe(store, 4)','PropertyStringSafe(store, 3)','PropertyStringSafe(store, 2)','Task.Run(RefreshShortcutInfos)']), 'Metadonnees PWA HWND et indexation hors interface')
check('ChatGPT' not in pwa and 'Odoo' not in pwa, 'Pas de reconnaissance par noms des exemples utilisateur')
matcher=read(W/'Browser/PwaWindowMatcher.cs')
check('cw.Kind != "popup"' in matcher and 'windows.Any(other' in matcher and '!w.minimized' in matcher, 'Deduplication conserve les cas ambigus')
main=read(A/'MainActivity.kt')
check('NetworkClient.state(p)' in main and 'NetworkClient.touchWindow' in main, 'Android utilise instantane groupe et toucher autoritatif')
check('sessionPresence.update' in main and 'sessionPresence.clear()' in main, 'Conservation temporaire et nettoyage des metadonnees de session')
check('GroupCloseSafety.plan' in main and (A/'GroupCloseSafety.kt').exists(), 'Fermeture de groupe protegee')
net=read(A/'NetworkClient.kt')
check('/api/v1/state' in net and 'HTTP 404' in net, 'Repli de lecture ancien protocole seulement sur indisponibilite explicite')
check('setView(map,' not in main, 'Regression overload AlertDialog absent')
background=read(B/'src/background.js')
check('browserSessionId(chrome.storage.session)' in background and 'originPort' in background, 'Session et ports sources dissocies')
check('touchTab' in background and (B/'src/command-queue.mjs').exists(), 'Commandes tactiles et file par parent')
commands=read(B/'src/commands.mjs')
code='\n'.join(line for line in commands.splitlines() if not line.lstrip().startswith('//'))
check(not re.search(r'chromeApi\.(windows\.create|tabs\.move)\s*\(',code), 'Aucun appel de detachement dans le dispatcher')
check('chromeApi.tabs.remove(cmd.tabId)' in commands, 'Fermer un onglet cible cet onglet')
protocol=read(B/'src/protocol.mjs')
check('guessPwaAppLabel' not in protocol and 'deadlineUtcMs' in protocol, 'Pas de PWA inferee du popup ; delai des commandes borne')
for file in list((R/'TaskbarTouch-Android/app/src/main').rglob('*.xml'))+list((R/'TaskbarTouch-Windows-VisualStudio').rglob('*.csproj')):
    ET.parse(file)
check(True, 'XML ressources et projets syntaxiquement lisibles (pas un build)')
for f in ['AUDIT.md','RECHERCHE_OFFICIELLE.md','CHANGEMENTS.md','RECETTE.md','SUIVI_CDC.md','TESTS.md']:
    check((R/'docs/R9.9'/f).is_file(), 'Document '+f+' present')
print('R9.9 STATIQUE OK. Aucune compilation native ni preuve materielle implicite.')
