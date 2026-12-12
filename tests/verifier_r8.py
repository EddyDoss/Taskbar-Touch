#!/usr/bin/env python3
"""R8: validation des changements de gestes et d'activation (statique ; matériel requis)."""
from pathlib import Path
import xml.etree.ElementTree as ET
R=Path(__file__).resolve().parents[1]
a=R/'TaskbarTouch-Android'
w=R/'TaskbarTouch-Windows-VisualStudio'
main=a/'app/src/main/java/com/taskbartouch/app'
win=w/'src/TaskbarTouch.Agent/Windows'

def check(condition, msg):
    assert condition, msg
    print('OK R8 | '+msg)

build=(a/'app/build.gradle.kts').read_text()
check('versionCode = 8' in build and 'versionName = "0.3.7-r8"' in build, 'Version R8 Android incrémentée')
csproj=ET.parse(w/'src/TaskbarTouch.Agent/TaskbarTouch.Agent.csproj').getroot()
check(csproj.findtext('.//Version')=='0.3.6', 'Agent Windows R8 recompilation obligatoire')
gesture=(main/'KioskTouchGestures.kt').read_text()
targets=(main/'ScreenTargetsView.kt').read_text()
adapter=(main/'TaskbarAdapter.kt').read_text()
check('onSingleTapConfirmed' in gesture and 'if (exclusiveDouble) single()' in gesture
      and 'if (!exclusiveDouble && !secondTap) single()' in gesture,
      'Simple appui confirmé en mode exclusif : pas de commande prématurée')
check('exclusiveDouble = true' in targets and
      'double = { dispatch(screen, true) }' in targets and
      'single = { dispatch(screen, false) }' in targets,
      'Mini-plan : simple déplacement, double déplacement ET agrandissement')
check(adapter.count('exclusiveDouble = !isGroup && item.kind == "tab"') == 2,
      'Double appui onglet sur ligne : pas de double détachement, fenêtres natives immédiates')
planner=(main/'WindowActionPlanner.kt').read_text()
check('window.kind == "tab" && window.monitorId == destination && !maximize' in planner and
      'window.kind != "tab" && window.monitorId == destination && !maximize' in planner,
      "Double appui force l'action MOVE/MAXIMIZE même sur écran courant")
activation=(win/'WindowActivation.cs').read_text()
native=(win/'NativeWindows.cs').read_text()
check('BringWindowToTop' in activation and 'SetForegroundWindow' in activation and
      'AttachThreadInput' in activation and 'finally' in activation and
      'AttachThreadInput(callerThread, attached[i], false)' in activation,
      'Focus renforcé avec détachement garanti des threads')
check('GetCurrentThreadId' in native and 'AttachThreadInput' in native and
      'BringWindowToTop' in native, 'Imports Win32 disponibles')
check('HWND_TOPMOST' not in activation and 'SendInput' not in activation and
      'LockSetForegroundWindow' not in activation,
      'Aucun TOPMOST, Alt simulé ni modification globale du verrou système')
manager=(win/'WindowManager.cs').read_text()
check('if (!onTarget || !maximize)' in manager and
      'WindowActivation.BringForward(hwnd.Value)' in manager and
      'NativeWindows.SW_MAXIMIZE' in manager,
      'Double sur écran courant : pas de recentrage intempestif avant agrandissement')
api=(w/'src/TaskbarTouch.Agent/Network/ApiServer.cs').read_text()
client=(main/'NetworkClient.kt').read_text()
ui=(main/'MainActivity.kt').read_text()
check('r.focused' in api and 'allowFocusConflict = true' in client and
      'result.has("focused")' in ui, 'Focus refusé signalé sans faux échec du déplacement')
check('groupAutoCollapseMs = 10_000L' in ui and
      'ui.postDelayed(groupAutoCollapse, groupAutoCollapseMs)' in ui and
      'expanded.clear()' in ui and 'requestRedraw()' in ui,
      'Groupes ouverts : repli automatique après 10 secondes')
check('if (pointerDown || scrollInProgress)' in ui and
      'restartGroupAutoCollapse()' in ui and
      'ui.removeCallbacks(groupAutoCollapse)' in ui and
      'override fun onPause()' in ui,
      'Pas de repli pendant geste/défilement, remise à zéro et nettoyage lifecycle')
settings=(main/'SettingsPanel.kt').read_text()
check('Groupes : repli auto 10 s' in settings,
      'Comportement expliqué dans les paramètres, sans nouvel élément dans le kiosque')
check((R/'docs/RECETTE/R8_FOCUS_DOUBLE_TAP.md').exists(), 'Recette de test réel R8 fournie')
print('R8 SOURCE OK — les builds Windows/Android et le focus sur PC réel restent à vérifier.')
