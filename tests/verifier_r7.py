#!/usr/bin/env python3
"""Contrôles R7. Ne remplace pas une compilation Android ni des tests tactiles."""
from pathlib import Path
import re, zipfile, json, xml.etree.ElementTree as ET
ROOT = Path(__file__).resolve().parents[1]
APP = ROOT / 'TaskbarTouch-Android'
SRC = APP / 'app/src/main/java/com/taskbartouch/app'
RES = APP / 'app/src/main/res/drawable-nodpi'

def check(v, msg):
    assert v, msg
    print('OK | ' + msg)

build = (APP / 'app/build.gradle.kts').read_text()
check(('versionCode = 7' in build and 'versionName = "0.3.6-r7"' in build) or
      ('versionCode = 8' in build and 'versionName = "0.3.7-r8"' in build),
      'Socle de la version R7/R8 conservé')
check(all(x in build for x in ('targetSdk = 36', 'compileSdk = 36', 'minSdk = 26')),
      'Compatibilité Android API26..36')
icon = (SRC/'TaskbarIcons.kt').read_text()
identity = (SRC/'AppIdentity.kt').read_text()
check('if (row.isGroup)' in icon and 'AppIdentity.fixedGroupBrand(row.groupKey)' in icon and
      icon.index('AppIdentity.fixedGroupBrand(row.groupKey)') < icon.index('val base64'),
      'Groupe Chrome utilise marque AVANT le PNG de sa PWA')
check('"chrome" -> R.drawable.taskbar_brand_chrome' in icon and
      '"edge" -> R.drawable.taskbar_brand_edge' in icon,
      'Marques distinctes Chrome/Edge')
check('fixedGroupBrand' in identity and '"chrome" -> "chrome"' in identity,
      'Règle pure normalisée pour les groupes')
for name in ('chrome', 'edge'):
    f = RES/f'taskbar_brand_{name}.png'
    check(f.is_file() and f.stat().st_size>1000 and f.read_bytes().startswith(b'\x89PNG\r\n\x1a\n'),
          f'Logo groupe {name} correctement embarqué')
layout=(SRC/'ScreenTargetLayout.kt').read_text()
view=(SRC/'ScreenTargetsView.kt').read_text()
adapter=(SRC/'TaskbarAdapter.kt').read_text()
check('const val CELL_DP = 40' in layout and 'const val COMFORT_CELL_DP = 48' in layout and
      'private const val MAX_SPATIAL_COLUMNS = 3' in layout,
      'Mini-plan compact + mode Confort')
check('ScreenTargetLayout.plan' in view and 'FrameLayout' in view and 'BUTTON_INSET_DP' in view,
      'Boutons visibles séparés de leur cible tactile')
check('top.addView(targets' in adapter and 'card.addView(top' in adapter and
      'card.addView(view' not in adapter and 'top.addView(view' not in adapter,
      'Boutons écrans à droite du titre, sans seconde rangée pleine largeur')
activity=(SRC/'MainActivity.kt').read_text()
check('adapter.comfortableTargets' in activity and 'planRows' in activity and
      'ScreenTargetLayout.widthBudgetDp' in activity,
      'Lignes et mini-plan mesurés avec une même largeur disponible')
settings=(SRC/'SettingsPanel.kt').read_text()
check('Disposition réelle compacte' in settings and 'Ligne horizontale compacte' in settings and
      ('Taskbar Touch R7' in settings or 'Taskbar Touch R8' in settings), 'Préférences et affichage R7/R8')
cs=ET.parse(ROOT/'TaskbarTouch-Windows-VisualStudio/src/TaskbarTouch.Agent/TaskbarTouch.Agent.csproj').getroot()
manifest=json.loads((ROOT/'TaskbarTouch-Browser/manifest.json').read_text())
check(cs.findtext('.//Version') in ('0.3.5','0.3.6') and manifest['version']=='0.3.5',
      'Agent Windows / extension compatibles, protocole constant')
check((ROOT/'docs/RECETTE/R7_ICO_CHROME_ET_MINIPLAN_COMPACT.md').is_file(),
      'Recette de validation sur matériel fournie')
print('R7 SOURCE OK — compilation APK et essai des 5 écrans sur matériel toujours nécessaires.')
