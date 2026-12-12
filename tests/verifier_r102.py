#!/usr/bin/env python3
"""Current R10.2 source guards. Historic version/hash-specific R10/R10.1 guards remain historical.
These guards do not compile APK/EXE or replace behavioural/native tests.
"""
from pathlib import Path
import json,re,hashlib,runpy,xml.etree.ElementTree as ET
R=Path(__file__).resolve().parents[1];A=R/'TaskbarTouch-Android/app/src/main/java/com/taskbartouch/app';W=R/'TaskbarTouch-Windows-VisualStudio/src/TaskbarTouch.Agent';B=R/'TaskbarTouch-Browser'
read=lambda p:p.read_text(encoding='utf-8-sig')
runpy.run_path(str(R/'tests/verifier_r99.py'))
n=0
def check(ok,msg):
 global n
 assert ok,msg
 n+=1;print('R10.2 STATIC:',msg)
r=json.loads(read(R/'release.json'));m=json.loads(read(B/'manifest.json'))
check((r['release'], r['base']) in (('R10.2-HF1','R10.2'), ('R10.2-HF2','R10.2-HF1')),'explicit R10.2 base with startup HF1 retained')
check(r['android']['version_code']==23 and r['android']['version_name']=='0.4.2-r10.2-hf1','Android upgrade metadata')
check(r['browser']['version']==r['windows']['version']==m['version']=='0.4.2.1','component versions aligned')
main=read(A/'MainActivity.kt');adapter=read(A/'TaskbarAdapter.kt');gesture=read(A/'KioskTouchGestures.kt')
api=read(W/'Network/ApiServer.cs');remote=read(W/'Network/ApiServer.R10.cs');net=read(A/'NetworkClient.kt')
check('TrayPanel' not in main and not (A/'TrayPanel.kt').exists(),'remote tray entry/module removed')
check('tray_grid' not in read(A/'SettingsPanel.kt') and 'showTray' not in main,'obsolete tray preference not exposed')
check('/api/v1/tray' not in remote and (not (W/'Remote/TrayAccess.cs').exists() or 'Compile Remove="Remote\\TrayAccess.cs"' in read(W/'TaskbarTouch.Agent.csproj')),'remote tray routes removed; leftover source excluded')
check('Microsoft.WindowsDesktop.App.WPF' not in read(W/'TaskbarTouch.Agent.csproj'),'unused UIA framework removed')
check('NotifyIcon' in read(W/'UI/TrayAgentContext.cs') and 'RequestQuit' in read(W/'UI/SettingsForm.cs'),'agent tray icon and Quit remain')
check('R10Policy.destination(null,favoriteScreenId,screens).ifBlank{window.monitorId}' in main,'window layout destination preserved')
check('swipeMinimize' in gesture and 'RowSwipePolicy.resolve' in gesture,'partial and long gestures use explicit policy')
check('swipeSurface.translationX = dx' in gesture and 'ACTION_CANCEL' in gesture and 'ACTION_POINTER_DOWN' in gesture,'direct following and cancellation preserved')
check('swipeClose?.invoke()' in gesture and 'withEndAction' not in gesture,'closing independent of animation completion')
check('if(row.isGroup || item.kind=="launcher")null' in adapter,'no accidental group/launcher minimization')
check('NetworkClient.minimizeWindow(p, window.windowId ?: window.id)' in main,'tab minimize uses parent')
check('pinnedGroups' in main and 'groupPresence.update' in main,'group session metadata with transient grace')
check('BrowserGrouping.rows(visibleItems, pinned, expanded, pinnedGroups)' in main,'group favourites integrated in kiosk')
check('GroupBoundaries.decorate(rows)' in main and 'sectionLine' in adapter,'visible group ends without inserted rows')
check('override fun hasStableIds()=true' in adapter and 'if(h.binding==binding)' in adapter,'stable IDs and recycled holders retained')
check('prepareReveal' in main and 'settleReveals' in main,'no animation-driven reshuffling under finger')
check('groupHeightDp(rowHeight: Int, visibleCount: Int): Int = rowHeight' in read(A/'TaskbarLogic.kt'),'uniform group/window heights')
check('pauseTimeout' in read(A/'RemotePanel.kt') and 'timeoutHolds' in read(A/'InactivityDialog.kt'),'power confirmation holds inactivity timeout')
check('/api/v1/remote/power/prepare' in remote and '/api/v1/remote/power/confirm' in remote,'two-step power routes')
check(api.index('MapR10(web)')>api.index('X-Device-Token'),'new routes behind device authentication')
check('X-Device-Id' in remote and '_powerConfirmations.Consume' in remote,'confirmation bound to authenticated phone')
power=read(W/'Remote/PowerCommands.cs');store=read(W/'Remote/PowerConfirmationStore.cs')
check('RandomNumberGenerator.GetBytes(24)' in store and 'LifetimeMs = 30_000' in store and '_pending.Clear()' in store,'short-lived one-use confirmations')
check('ExitWindowsEx(flags' in power and 'SeShutdownPrivilege' in power and 'finally' in power,'native power request/privilege cleanup')
flags=power[power.index('uint flags'):power.index('SafeAccessTokenHandle?')]
check('0x00000008u' in flags and '0x00000002u' in flags and '0x00000004u' not in flags and '0x00000010u' not in flags,'no forced logoff/shutdown flags')
check('Process.Start' not in power and 'POWER_REQUESTED' in power,'no arbitrary executable, no claim of completed shutdown')
hub=read(W/'Browser/BrowserBridgeHub.cs');bg=read(B/'src/background.js')
check('SupportsR10' not in hub and 'trop ancienne' not in hub,'obsolete blanket version gate removed')
check('RequireCapabilityAsync' in hub and 'capabilitiesRequest' in hub and '750' in hub,'bounded capability refresh before reporting unavailable feature')
check('BROWSER_CAPABILITIES_UNKNOWN' in hub and 'BROWSER_CAPABILITY_MISSING' in hub and 'BROWSER_RECONNECTING' in hub,'unknown/missing/disconnected distinguished')
check('peer.ProbeId' in hub and 'peer.CapabilityGuard.Release' in hub,'probe connection matching and semaphore release')
check('capabilityInfo(chrome.runtime)' in bg and 'originPort' in bg,'runtime version and results bound to originating port')
check('r.code' in api and 'UiText.bridgeError' in net,'structured diagnostic reaches Android')
check('ConnectionSummary' in read(W/'UI/SettingsForm.cs'),'connected version shown on Windows')
check('private val placeholder = Regex("\\\\{[0-9]+\\\\}")' in read(A/'UiText.kt'),'HF1 ICU escaped closing brace retained')
tutor=read(A/'InteractiveTutorial.kt');model=read(A/'TutorialModel.kt')
check('TaskbarAdapter(host,style' in tutor and 'TutorialDesktopView' in tutor,'tutorial reuses real kiosk row and fictitious desktop')
check('NetworkClient' not in tutor and 'Pairing' not in tutor,'tutorial has no remote action channel')
check('"minimize","swipe","long"' in model and 'fun retry()' in model,'seven exercises with reset after mistaken gestures')
check('view.layoutParams=FrameLayout.LayoutParams' in tutor,'tutorial reused row gets correct host LayoutParams')
res=R/'TaskbarTouch-Android/app/src/main/res';fr={};en={};ids=set();draw={p.stem for p in res.rglob('*') if p.is_file() and p.parent.name.startswith('drawable')}
for folder,target in [('values',fr),('values-en',en)]:
 for p in (res/folder).glob('*.xml'):
  for e in ET.parse(p).getroot():
   if e.tag=='string':
    assert e.get('name') not in target,(p,e.get('name'))
    target[e.get('name')]=e.text or ''
   if e.tag=='item' and e.get('type')=='id':ids.add(e.get('name'))
for p in A.glob('*.kt'):
 for kind,key in re.findall(r'(?<!android\.)\bR\.(string|drawable|id)\.(\w+)',read(p)):
  assert key in (fr if kind=='string' else draw if kind=='drawable' else ids),(p,kind,key)
check(True,'all Kotlin resource references resolved by source inventory')
check(all(k in en and en[k] for k in fr if k.startswith('r102_')),'new strings translated FR/EN')
for p in list(res.rglob('*.xml'))+list(W.rglob('*.resx'))+list(R.rglob('*.csproj')):ET.parse(p)
check(True,'XML resources/project files parse')
check('PublishSingleFile' in read(W/'TaskbarTouch.Agent.csproj'),'single Windows EXE remains configured')
check('billing = false' in remote and not any('billingclient' in read(p) for p in R.rglob('*.kts')),'no monetization')
print(f'R10.2 : {n} current guards plus R9.9 reliability guards; NOT a native build or performance benchmark.')
