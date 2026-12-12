#!/usr/bin/env python3
"""R9.3 : contrôle statique des garanties (ne compile pas Windows et Android)."""
from pathlib import Path
root=Path(__file__).resolve().parents[1]
win=root/'TaskbarTouch-Windows-VisualStudio/src/TaskbarTouch.Agent'
android=root/'TaskbarTouch-Android/app/src/main/java/com/taskbartouch/app'
resolver=(win/'Windows/WindowAppIdentityResolver.cs').read_text()
manager=(win/'Windows/WindowManager.cs').read_text()
bridge=(win/'Browser/BrowserBridgeHub.cs').read_text()
form=(win/'UI/SettingsForm.cs').read_text()
main=(android/'MainActivity.kt').read_text()
identity=(android/'AppIdentity.kt').read_text()
assert 'SHGetPropertyStoreForWindow' in resolver and 'PropertyString' in resolver
assert 'ComApartment' in resolver and 'com?.Dispose()' in resolver
assert 'IShellLinkW' in resolver and 'IPersistFile' in resolver and 'HasAppLaunchArgument' in resolver
assert 'ImplicitAppShortcuts' in resolver and 'User Pinned' in resolver
assert 'GetArguments' in resolver and '--app-id=' in resolver
assert 'string? browser = BrowserForPwa' in resolver
assert 'BrowserFromBase(executable, appId)' in resolver
assert '_appIds.Inspect' in manager and 'x.Inspection.Pwa?.AppId' in manager
assert 'x.Inspection.ObservedAppId' in manager
assert 'w.observedAppId ?? "absent"' in form
assert 'Agent R9.5 (v0.3.11)' in form and 'SelectedIndexChanged' in form
assert 'string windowApplication = browser' in bridge
assert 'PwaWindowMatcher.ConfirmedParents' in bridge and 'SamePwaTitle' not in bridge
assert 'return windows + tabItems' in main
assert 'TaskbarActionPolicy.decide' in main
assert 'onFavorite = { id ->' in main
assert 'chromiumPwaId' in identity and 'verifiedNativePwa' in identity
assert 'versionCode = 14' in (root/'TaskbarTouch-Android/app/build.gradle.kts').read_text()
assert '<Version>0.3.11</Version>' in (win/'TaskbarTouch.Agent.csproj').read_text()
assert (root/'TaskbarTouch-Android/tests/R93PwaIdentitySafetyTest.kt').exists()
print('R9.3 : sûreté regroupement PWA, diagnostic HWND et gestes R9.2 vérifiés (source uniquement).')
