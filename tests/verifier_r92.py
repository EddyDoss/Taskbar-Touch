#!/usr/bin/env python3
"""Checks static guarantees of the R9.2 PWA null fix. Supplement to Kotlin JVM tests."""
from pathlib import Path
p = Path(__file__).resolve().parents[1]
a = p/'TaskbarTouch-Android/app/src/main/java/com/taskbartouch/app'
main=(a/'MainActivity.kt').read_text()
logic=(a/'TaskbarLogic.kt').read_text()
identity=(a/'AppIdentity.kt').read_text()
source=(p/'TaskbarTouch-Windows-VisualStudio/src/TaskbarTouch.Agent/Windows/WindowAppIdentityResolver.cs').read_text()
assert 'if (isNull(key)) null' in main
assert all(f'o.optionalWireText("{field}")' in main for field in ('pwaId','pwaName','pwaBrowser','windowId'))
assert 'o.optionalWireText("iconPngBase64") ?: o.optionalWireText("faviconPngBase64")' in main
assert 'return windows + tabItems' in main  # R9.3 ne perd aucun onglet par ressemblance de titre
assert 'isVerifiedNativePwa: Boolean' in logic
assert 'AppIdentity.optionalText(pwaName)' in logic
assert 'verifiedNativePwa(' in identity and 'chromiumPwaId' in identity
assert 'IsChromiumProcess(executable)' in source
assert (p/'TaskbarTouch-Android/tests/R92PwaNullRegressionTest.kt').is_file()
assert 'versionCode = 14' in (p/'TaskbarTouch-Android/app/build.gradle.kts').read_text()
print('R9.2 SOURCE PWA NULL GUARDS: ALL CHECKS OK')

form = (p/'TaskbarTouch-Windows-VisualStudio/src/TaskbarTouch.Agent/UI/SettingsForm.cs').read_text()
assert '_windows.Columns.Add("Détection"' in form and 'PWA · {w.pwaBrowser}' in form
assert 'CoInitializeEx' in source and 'CoUninitialize' in source and 'com?.Dispose()' in source
assert '<Version>0.3.11</Version>' in (p/'TaskbarTouch-Windows-VisualStudio/src/TaskbarTouch.Agent/TaskbarTouch.Agent.csproj').read_text()
print('R9.2 WINDOWS DIAGNOSTIC + COM INITIALIZATION: SOURCE GUARDS OK')
