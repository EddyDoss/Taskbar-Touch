#!/usr/bin/env python3
"""R9.7: offline source contracts, NOT Windows/Android compilation or touchscreen simulation."""
from pathlib import Path
from hashlib import sha256
import re
R=Path(__file__).resolve().parents[1]
W=R/'TaskbarTouch-Windows-VisualStudio'
A=W/'src/TaskbarTouch.Agent'
D=R/'TaskbarTouch-Android/app/src/main/java/com/taskbartouch/app'
B=R/'TaskbarTouch-Browser'
read=lambda p:p.read_text(encoding='utf-8-sig')
def check(assertion, name):
    assert assertion,name
    print('OK '+name)
check((A/'Program.cs').is_file() and not (W/'src/TaskbarTouch.BrowserHost').exists() and
      'TaskbarTouch.BrowserHost' not in read(W/'TaskbarTouch.sln'), 'Un seul projet WinForms, BrowserHost séparé absent')
publish=read(W/'scripts/PUBLIER-EXE-PORTABLE.ps1')
check("$hostProject" not in publish and "un seul TaskbarTouch.Agent.exe" in publish and
      'TaskbarTouch.BrowserHost.exe' not in publish, 'Publication mono EXE autonome')
program=read(A/'Program.cs')
check('chrome-extension://' in program and 'NativeHostProcess.Run()' in program and
      program.index('NativeHostProcess.Run()') < program.index('new Mutex('), 'Mode Native Messaging avant mutex tray')
reg=read(A/'Browser/BrowserHostRegistration.cs')
check('return executable;' in reg and 'HostExecutable()' in reg and 'allowed_origins' in reg and 'PreviousRegisteredIds()' in reg and
      'ClearRegistrations();' not in reg[reg.index('if (ids.Length == 0)'):reg.index('var exe = HostExecutable();')],
      'Pont sécurisé vers même EXE, pas effacé par un scan temporaire vide')
check('TaskbarTouch.Agent.exe' in read(W/'PUBLIER-EXE-PORTABLE.cmd'), 'Script Windows mono EXE')
for name,fn in [('Protocol','protocol.mjs'),('Background','background.js'),('Commands','commands.mjs')]:
    actual=sha256((B/'src'/fn).read_bytes()).hexdigest().upper()
    check('Trusted'+name+'R97Sha256 = "'+actual+'"' in reg, 'SHA extension '+fn+' exact')
main=read(D/'MainActivity.kt')
logic=read(D/'TaskbarLogic.kt')
gest=read(D/'KioskTouchGestures.kt')
adapter=read(D/'TaskbarAdapter.kt')
check('fun groupHeightDp(rowHeight: Int, visibleCount: Int): Int = rowHeight' in logic and
      'val height = rowHeightDp' in adapter, 'Groupes et fenêtres ont même hauteur')
check('sortedByDescending { it.lastActive }' not in logic and 'stableItemOrder' in main and
      'items = orderedItems' in main and 'touchQuietUntil' in main, 'Ordre stable et redraw différé pendant les gestes')
check('onDown(id, event, nearPx)' in gest and 'onTapUp(' in gest and
      'if (!close) clearPending(execute = true)' in gest, 'Double appui par ID, autre ligne libérée immédiatement')
check('abs(dx) >= distance' in gest and 'swipeClose()' in gest and 'abs(dx) > abs(dy)' in gest and
      'immediateSingle = isGroup' in adapter, 'Fermeture bilatérale sécurisée, groupe instantané')
check('fun close(window: TaskWindow)' in adapter and 'override fun close(window: TaskWindow)' in main and
      'fun closeTab' in read(D/'NetworkClient.kt'), 'Swipe Android vers endpoints dédiés')
api=read(A/'Network/ApiServer.cs')
for route in ('/api/v1/windows/close','/api/v1/tabs/close','/api/v1/windows/toggle-maximize','/api/v1/tabs/toggle-maximize'):
    check(route in api and route in read(D/'NetworkClient.kt'), 'Route action : '+route)
check('WM_CLOSE' in read(A/'Windows/WindowManager.cs') and 'PostMessage' in read(A/'Windows/NativeWindows.cs'),
      'Windows ferme normalement sans tuer le processus')
commands=read(B/'src/commands.mjs')
check('chromeApi.tabs.remove(cmd.tabId)' in commands and 'chromeApi.windows.create(' not in commands,
      'Fermeture du seul onglet, jamais de détachement')
check('screens.take(5)' in main and 'popup.menu.addSubMenu' in main and
      'fun toggleMaximize' in main and 'private fun minimize' in main,
      'Menu long complet avec destinations 1–5')
check('versionCode = 16' in read(R/'TaskbarTouch-Android/app/build.gradle.kts') and
      '<Version>0.3.13</Version>' in read(A/'TaskbarTouch.Agent.csproj'), 'Versions Android / Windows R9.7')
print('R9.7 SOURCE CHECK PASS — compilation et gestes sur matériel à vérifier')
