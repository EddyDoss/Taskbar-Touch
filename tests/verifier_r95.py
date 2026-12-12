#!/usr/bin/env python3
"""R9.5 : contrat anti-perte de fenêtres et adaptation PWA.
Il ne remplace pas la compilation réelle WinForms/Android.
"""
from pathlib import Path

root = Path(__file__).resolve().parents[1]
win = root / 'TaskbarTouch-Windows-VisualStudio/src/TaskbarTouch.Agent'
android = root / 'TaskbarTouch-Android/app/src/main/java/com/taskbartouch/app'
read = lambda p: p.read_text(encoding='utf-8')
resolver = read(win/'Windows/WindowAppIdentityResolver.cs')
manager = read(win/'Windows/WindowManager.cs')
bridge = read(win/'Browser/BrowserBridgeHub.cs')
matcher = read(win/'Browser/PwaWindowMatcher.cs')
app = read(android/'AppIdentity.kt')
main = read(android/'MainActivity.kt')
logic = read(android/'TaskbarLogic.kt')
form = read(win/'UI/SettingsForm.cs')

checks = [
    ('SHGetPropertyStoreForWindow' in resolver and '9F4C2855-9F79-4B39-A8D0-E1D42DE1D5F3' in resolver,
     'Lecture de PKEY_AppUserModel_ID sur HWND'),
    ('ChromiumWebAppId' in resolver and '_crx_[a-p]{32}' in resolver and 'BrowserFromBase' in resolver,
     'Classification Chromium app par AUMID + navigateur'),
    ('ShortcutInfos().GetValueOrDefault(appId)' in resolver and 'HasAppLaunchArgument' in resolver,
     'Raccourci PWA de même AUMID obligatoire pour variante non canonique'),
    ('WindowAppIdentityResolver.Inspection Inspection, System.Drawing.Rectangle Bounds' in manager and
     'x.Bounds.Width' in manager and 'x.Inspection.Pwa?.AppId' in manager,
     'Identité native et bornes géométriques sans exposer de HWND'),
    ('ConfirmedParents(' in matcher and 'countByNative' in matcher and 'countByParent' in matcher,
     'Déduplication uniquement si appariement 1:1'),
    ('w.pwaId' in matcher and 'cw.TabCount != 1' in matcher and 'SameBrowser' in matcher and
     'SameGeometry' in matcher and 'SameTitle' in matcher,
     'PWA native vérifiée, mono-onglet, navigateur + position + titre concordants'),
    ('matchedParents = PwaWindowMatcher.ConfirmedParents' in bridge and
     '_tabs.Values.Where(t => !matchedParents.Contains(t.ParentId))' in bridge,
     'Ne supprime que le doublon extension confirmé'),
    ('return windows + tabItems' in main,
     'Aucune fenêtre native masquée par l’algorithme Android'),
    ('private val chromiumPwaId' in app and 'optionalText(appId)' in app and
     'groupKey(executable) != fromWire' in app,
     'Rejet des métadonnées nulles et des navigateurs incohérents'),
    ('val windowsInGroup = remaining(key)' in logic and 'TaskRow(item = window, favorite = true)' in logic,
     'Regroupements et favoris d’onglets R9.4 inchangés'),
    ('TaskbarActionPolicy.decide' in main and 'restartGroupAutoCollapse' in main,
     'Écran favori et repli temporisé préservés'),
    (any(x in form for x in ('Agent R9.5 (v0.3.11)', 'Agent R9.6 (v0.3.12)')) and 'w.observedAppId' in form,
     'Diagnostic agent Windows versionné avec AUMID observé'),
    (any(x in read(root/'TaskbarTouch-Android/app/build.gradle.kts') for x in ('versionCode = 14','versionCode = 15')) and
     any(x in read(win/'TaskbarTouch.Agent.csproj') for x in ('<Version>0.3.11</Version>','<Version>0.3.12</Version>')),
     'Versions Android et Windows de R9.5'),
]
for result, message in checks:
    print(('OK   ' if result else 'FAIL ') + message)
    if not result:
        raise SystemExit(1)
print('R9.5 : VALIDATION STATIQUE TERMINÉE — compilation Windows/Android à faire sur PC.')
