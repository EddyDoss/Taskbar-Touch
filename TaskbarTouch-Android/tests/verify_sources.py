"""Static structure check. This is NOT a substitute for a real Android build."""
from pathlib import Path
import re
import xml.etree.ElementTree as ET

base = Path(__file__).resolve().parents[1]
app = base / 'app/src/main'
for name in ['AndroidManifest.xml','res/drawable/taskbar_touch_icon.xml','res/values/strings.xml']:
    ET.parse(app/name)
files = list((app/'java/com/taskbartouch/app').glob('*.kt'))
assert len(files)>=11
for p in files:
    s=p.read_text(encoding='utf8')
    assert s.startswith('package com.taskbartouch.app\n'),p
    assert 'package fr.hdfit.s8pc' not in s
build=(base/'app/build.gradle.kts').read_text()
assert 'compileSdk = 36' in build and 'minSdk = 26' in build and 'targetSdk = 36' in build
wire=(base/'docs/CONTRAT-COMMUN-WINDOWS-CHROMIUM.md').read_text()
net=(app/'java/com/taskbartouch/app/NetworkClient.kt').read_text()
for route in ['/api/v1/displays','/api/v1/windows','/api/v1/windows/move',
              '/api/v1/windows/minimize','/api/v1/tabs','/api/v1/tabs/move']:
    assert route in wire and route in net,route
assert 'fingerprint' in net and 'X-Device-Token' in net
adapter=(app/'java/com/taskbartouch/app/TaskbarAdapter.kt').read_text()
gestures=(app/'java/com/taskbartouch/app/KioskTouchGestures.kt').read_text()
assert all(x in gestures for x in ('onTapUp(', 'onDown(', 'ACTION_MOVE', 'swipeClose', 'ACTION_CANCEL'))
assert 'KioskTouchGestures.install' in (app/'java/com/taskbartouch/app/ScreenTargetsView.kt').read_text()
assert 'immediateSingle = row.isGroup' in adapter  # R10.1: bound row state in a recycled Holder
assert 'ScreenTargetsView' in adapter
assert (app/'java/com/taskbartouch/app/ScreenTargetLayout.kt').exists()
assert 'ScreenTargetLayout.plan' in (app/'java/com/taskbartouch/app/ScreenTargetsView.kt').read_text()
ui=(app/'java/com/taskbartouch/app/MainActivity.kt').read_text()
assert 'FLAG_IMMERSIVE_STICKY' in ui or 'SYSTEM_UI_FLAG_IMMERSIVE_STICKY' in ui
assert 'discovery?.start()' in ui
assert 'store.save(replacement)' in ui
assert 'redrawList(true)' in ui
print(f'STATIC CHECK OK | Kotlin files: {len(files)} | XML OK | contract OK | source structure OK')
