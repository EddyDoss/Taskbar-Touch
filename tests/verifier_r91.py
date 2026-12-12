#!/usr/bin/env python3
"""Régression source R9.1. Les builds Android et Windows doivent rester effectués sur le PC."""
from pathlib import Path
import re
import json
from xml.etree import ElementTree as ET
r = Path(__file__).resolve().parents[1]
a = r/'TaskbarTouch-Android/app/src/main/java/com/taskbartouch/app'
w = r/'TaskbarTouch-Windows-VisualStudio/src/TaskbarTouch.Agent'
b = r/'TaskbarTouch-Browser'

def check(condition: bool, why: str):
    if not condition:
        raise AssertionError(why)
    print('OK   ' + why)

main = (a/'MainActivity.kt').read_text()
policy = (a/'TaskbarActionPolicy.kt').read_text()
logic = (a/'TaskbarLogic.kt').read_text()
adapter = (a/'TaskbarAdapter.kt').read_text()
icons = (a/'TaskbarIcons.kt').read_text()
header = (a/'KioskHeaderView.kt').read_text()
resolver = (w/'Windows/WindowAppIdentityResolver.cs').read_text()
manager = (w/'Windows/WindowManager.cs').read_text()
hub = (w/'Browser/BrowserBridgeHub.cs').read_text()
api = (w/'Network/ApiServer.cs').read_text()
commands = (b/'src/commands.mjs').read_text()

check('TaskbarActionPolicy.decide' in main and 'favoriteScreenId' in main and 'onFavorite = { id ->' in main,
      'Bandeau sélectionne le favori et lignes envoient vers le favori')
check('explicitMonitor == null && !maximize && window.foreground' in policy and
      'window.monitorId == destination' in policy,
      'Minimisation sur deuxième appui uniquement si déjà actif sur le favori')
check('val exclusiveTap = !isGroup' in adapter and 'exclusiveDouble = exclusiveTap' in adapter,
      'Double appui exclusif sur toutes les lignes actionnables')
check(('o.optString("pwaId"' in main or 'o.optionalWireText("pwaId")' in main) and
      'val pwaId: String?' in logic and 'val groupKey' in logic and
      ('"pwa|${pwaBrowser.lowercase()}|${pwaId.lowercase()}"' in logic or 'isVerifiedNativePwa' in logic),
      'Identité PWA stable et champs JSON facultatifs protégés')
check('SHGetPropertyStoreForWindow' in resolver and '9F4C2855-9F79-4B39-A8D0-E1D42DE1D5F3' in resolver and
      '_crx_' in resolver and 'ShellLinkObject' in resolver and 'IPersistFile' in resolver,
      'Agent lit AUMID Windows et cherche les raccourcis PWA')
check('x.Inspection.Pwa?.AppId' in manager and '_appIds.Inspect' in manager,
      'Fenêtres Windows exposent PWA ID / nom / navigateur')
check('GetTabs(_windows.ReadWindows())' in api and 'PwaWindowMatcher.ConfirmedParents' in hub,
      'Conservation des onglets non appariés ; masquage seulement d’un doublon PWA confirmé')
check('chromeApi.windows.create(' not in commands and 'chromeApi.windows.update(tab.windowId, pos)' in commands,
      'Déplacement d’onglet = déplacement de sa fenêtre parente, sans détacher')
check('row.groupKey == "explorer"' in icons and
      (r/'TaskbarTouch-Android/app/src/main/res/drawable/taskbar_brand_explorer.xml').is_file(),
      'Explorateur Windows conserve le dossier jaune')
check('screens.take(5)' in header and 'coerceAtMost(5)' in main,
      'Cinq boutons maximum, sélection favori préservée')
check(any('versionName = "' + name + '"' in (r/'TaskbarTouch-Android/app/build.gradle.kts').read_text()
          for name in ('0.3.9-r9.1', '0.3.10-r9.2', '0.3.11-r9.3', '0.3.12-r9.4', '0.3.13-r9.5')) and
      ET.parse(w/'TaskbarTouch.Agent.csproj').getroot().findtext('.//Version') in ('0.3.8','0.3.9','0.3.10','0.3.11') and
      json.loads((b/'manifest.json').read_text())['version']=='0.3.9',
      'Versions Android et Windows cohérentes avec la R9.3 ; extension 0.3.9')
print('R9.1 : contrôles de source réussis. Validation matérielle Windows/Android toujours nécessaire.')
