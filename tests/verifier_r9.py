from pathlib import Path
R=Path(__file__).resolve().parents[1]
checks=[]
def check(ok,msg):
    checks.append((ok,msg))
    print(('OK   ' if ok else 'FAIL ')+msg)
    if not ok: raise SystemExit(1)
main=(R/'TaskbarTouch-Android/app/src/main/java/com/taskbartouch/app/MainActivity.kt').read_text(encoding='utf-8')
adapter=(R/'TaskbarTouch-Android/app/src/main/java/com/taskbartouch/app/TaskbarAdapter.kt').read_text(encoding='utf-8')
identity=(R/'TaskbarTouch-Android/app/src/main/java/com/taskbartouch/app/AppIdentity.kt').read_text(encoding='utf-8')
protocol=(R/'TaskbarTouch-Browser/src/protocol.mjs').read_text(encoding='utf-8')
hub=(R/'TaskbarTouch-Windows-VisualStudio/src/TaskbarTouch.Agent/Browser/BrowserBridgeHub.cs').read_text(encoding='utf-8')
ui=(R/'TaskbarTouch-Android/app/src/main/java/com/taskbartouch/app/UiStyle.kt').read_text(encoding='utf-8')
form=(R/'TaskbarTouch-Windows-VisualStudio/src/TaskbarTouch.Agent/UI/SettingsForm.cs').read_text(encoding='utf-8')
check('TaskbarActionPolicy.decide' in main and 'minimize(window)' in main,
      'Appui simple sur élément déjà actif => minimisation')
check('val target = decision.destination' in main,
      "Les actions de ligne ciblent l'écran favori")
check('mergeWindowsAndTabs' in main and 'AppIdentity.isPwa' in main,
      'Fusion prudente fenêtres+onglets avec déduplication PWA')
check('exclusiveDouble = exclusiveTap' in adapter and 'val exclusiveTap = !isGroup' in adapter,
      'Double appui exclusif pour onglets et éléments déjà actifs')
check('fun isPwa' in identity and 'fun secondaryLabel' in identity and 'pwa|' in identity,
      'Identité applicative PWA supportée côté Android')
check('guessPwaAppLabel' in protocol and "kind === 'pwa'" in protocol and 'appLabel' in protocol,
      'Extension Chromium qualifie les fenêtres PWA')
check('MakePwaApplication' in hub and 'pwa|' in hub and 'GetString(win, "kind")' in hub,
      'Agent Windows convertit les PWA en identités applicatives stables')
check('surfaceRaised' in ui and 'glassButton' in ui and 'outlineSoft' in ui,
      'Nouveau style Android plus travaillé présent')
check('DrawMode = TabDrawMode.OwnerDrawFixed' in form and 'FlatStyle = FlatStyle.Flat' in form,
      'Habillage Windows plus soigné présent')
check((R/'docs/CHANGELOG_R9.md').exists() and (R/'docs/RECETTE/R9_UI_MINI_PWA.md').exists(),
      'Documentation R9 ajoutée')
print('R9 SOURCE OK — le build matériel reste à valider sur PC Windows + téléphone Android.')
