#!/usr/bin/env python3
"""R9.4 : tests statiques, qui ne remplacent pas la compilation APK."""
from pathlib import Path
root = Path(__file__).resolve().parents[1]
a = root/'TaskbarTouch-Android/app/src/main/java/com/taskbartouch/app'
logic = (a/'TaskbarLogic.kt').read_text(encoding='utf-8')
ui = (a/'MainActivity.kt').read_text(encoding='utf-8')
adapter = (a/'TaskbarAdapter.kt').read_text(encoding='utf-8')
chrome = (root/'TaskbarTouch-Browser/src/commands.mjs').read_text(encoding='utf-8')
check = lambda condition, message: (print(('OK   ' if condition else 'FAIL ') + message), condition)[1]
assert check('for (id in pinned)' in logic and 'TaskRow(item = window, favorite = true)' in logic,
             'Chaque onglet favori est présenté indépendamment et conserve son ID')
assert check('windowsInGroup.size' in logic and 'windowsInGroup.single()' in logic,
             'Groupes recalculés après épinglage, dernier élément affiché directement')
assert check('val pinLabel = if (window.kind == "tab")' in ui and 'pinned.add(window.id)' in ui,
             'Menu d’appui long pour épingler les onglets')
assert check('Onglet favori · reste dans sa fenêtre Chrome/Edge' in ui,
             'L’épinglage explique qu’il ne détache pas l’onglet')
assert check('"★ Favori · $subtitle"' in adapter,
             'Indication visuelle discrète des favoris')
assert check('window.windowId ?: window.id' in ui and 'TaskbarActionPolicy.decide' in ui,
             'Minimisation du parent Chromium et politique d’écran favori conservées')
assert check('await chromeApi.windows.create(' not in chrome and 'await chromeApi.windows.update(tab.windowId, pos)' in chrome,
             'Le mouvement déplace le parent : aucune création de fenêtre par appel')
assert check('versionCode = 14' in (root/'TaskbarTouch-Android/app/build.gradle.kts').read_text(),
             'Version APK augmentée pour la mise à jour R9.4')
print('R9.4 STATIC CHECK OK — SDK Android et vérification matérielle nécessaires pour valider l’APK')
