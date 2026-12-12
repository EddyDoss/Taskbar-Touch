#!/usr/bin/env python3
"""Source guards only. Behavioural tests and real builds are separate."""
import json, re, hashlib, base64, runpy
from pathlib import Path
import xml.etree.ElementTree as ET
R=Path(__file__).resolve().parents[1]
A=R/'TaskbarTouch-Android/app/src/main/java/com/taskbartouch/app'
W=R/'TaskbarTouch-Windows-VisualStudio/src/TaskbarTouch.Agent'
B=R/'TaskbarTouch-Browser'
checks=0
def text(p): return p.read_text(encoding='utf-8-sig')
def ok(value,label):
    global checks
    assert value,label
    checks+=1;print('OK STATIC R10:',label)
# Retain the baseline reliability guards: they are not a full build.
runpy.run_path(str(R/'tests/verifier_r99.py'))
r=json.loads(text(R/'release.json'));m=json.loads(text(B/'manifest.json'))
ok(r['release'] in ('R10','R10.1') and m['version']==r['browser']['version'],'coherent release and manifest')
all_cs='\n'.join(text(p) for p in W.rglob('*.cs'))
api=text(W/'Network/ApiServer.cs'); newapi=text(W/'Network/ApiServer.R10.cs')
ok(api.index('MapR10(web)')>api.index('X-Device-Token'),'R10 endpoints after authentication middleware')
routes=set(re.findall(r'web.Map(?:Get|Post|Delete)\("([^" ]+)',api+newapi))
for route in ['capabilities','preferences','remote/state','remote/action','remote/audio','windows/layout','tabs/layout','pins','pins/launch','tray','tray/invoke']:
    ok('/api/v1/'+route in routes,'declared endpoint '+route)
wm=text(W/'Windows/WindowManager.cs');desktop=text(W/'Remote/DesktopCommands.cs');pins=text(W/'Remote/PinnedApps.cs');tray=text(W/'Remote/TrayAccess.cs')
ok('string.IsNullOrEmpty(targetDisplayId)' in wm and 'toggleMaximize && onTarget' in wm,'current-screen fallback and double toggle')
ok('ms-settings:network-wifi' in desktop and 'ms-settings:bluetooth' in desktop,'settings pages only')
ok('"unknown"' not in desktop and 'Commande non prise en charge' in desktop,'closed command catalogue')
ok('Fingerprint(e.File) != e.Hash' in pins and 'ProcessStartInfo(e.File)' in pins,'only inventoried unchanged shortcut launches')
ok('w.pwaId != null' in pins and 'observedAppId' in pins,'PWA not merged by browser EXE')
ok('partial' in pins and 'Quick Launch' in pins,'partial shortcut catalogue explicitly labelled')
ok('ReadProcessMemory' not in tray and 'InvokePattern' in tray and 'deadline' in tray,'tray uses bounded UIA, not process memory')
ok('rect.Width > 72' in tray and 'rect.Height > 72' in tray,'tray icon-only image bounds')
ok('ABM_SETSTATE' in text(W/'Remote/TaskbarState.cs') and 'flags & ~1UL' in text(W/'Remote/TaskbarState.cs'),'preserve taskbar state flags')
main=text(A/'MainActivity.kt');adapter=text(A/'TaskbarAdapter.kt');tutorial=text(A/'InteractiveTutorial.kt')
ok('BrowserGrouping.rows' in main and 'R10Policy.PIN_GROUP' in main,'real browser hierarchy and bottom launcher section')
ok('monitors.size==1' in re.sub(r'\s+','',adapter) and 'LayoutButtonsView' in adapter,'single-screen row controls wired')
ok('NetworkClient' not in '\n'.join(l for l in tutorial.splitlines() if not l.strip().startswith('/')) and 'Pairing' not in tutorial,'tutorial accepts no remote connection')
ok('interactive' in tutorial and 'KioskTouchGestures.install' in tutorial,'tutorial uses real gesture recognizer')
ok('pcPreferences.favorite' in main and 'favoriteScreenId=R10Policy.select' in main,'per-PC nullable favorite')
ok('preferencesAt<20000L' in main and 'LocalPreferences.Update(language, hide, true)' in newapi,'phone preference heartbeat wired')
ok('setView(map,' not in main,'no invalid AlertDialog overload')
ok('requestWindowFeature' in text(A/'InactivityDialog.kt').split('override fun show()')[0],'dialog title feature set before content')
# XML/resource consistency, not an aapt build.
res=R/'TaskbarTouch-Android/app/src/main/res'
def resources(folder):
    values={}
    for p in folder.glob('*.xml'):
        root=ET.parse(p).getroot()
        for e in root:
            if e.get('name'):
                key=(e.tag,e.get('name'));assert key not in values,(p,key)
                values[key]=e
    return values
fr=resources(res/'values');en=resources(res/'values-en')
refs=set(re.findall(r'R.string.(\w+)', '\n'.join(text(p) for p in A.glob('*.kt'))))
ok(all(('string',k) in fr for k in refs),'all Kotlin string references declared')
ok(all(('string',k) in en for k in refs if k.startswith('r10_')),'all R10 strings translated EN')
ok(len(fr[('string-array','legacy_source')])==len(en[('string-array','legacy_translation')]),'legacy UI locale arrays aligned')
for p in list(res.rglob('*.xml'))+list(W.rglob('*.resx'))+list(R.rglob('*.csproj')):ET.parse(p)
ok(True,'all resource/project XML parsed')
for lang in ['fr','en']:
    locale=json.loads(text(B/f'_locales/{lang}/messages.json'))
    ok(all(x.get('message') for x in locale.values()),'browser nonempty locale '+lang)
ok('billing = false' in newapi and not any('com.android.billingclient' in text(p) for p in R.rglob('*.kts')),'no trial, billing or subscription dependency')
print(f'R10 STATIC: {checks} new checks, plus baseline guards; no native compilation claimed.')
