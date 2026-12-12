"""R10.1 source/resource guards. Not an Android/.NET build or a performance benchmark."""
from pathlib import Path
import hashlib,json,re,runpy
import xml.etree.ElementTree as ET
R=Path(__file__).resolve().parents[1]
A=R/'TaskbarTouch-Android/app/src/main/java/com/taskbartouch/app'
W=R/'TaskbarTouch-Windows-VisualStudio/src/TaskbarTouch.Agent'
B=R/'TaskbarTouch-Browser'
read=lambda p:p.read_text(encoding='utf-8-sig')
runpy.run_path(str(R/'tests/verifier_r10.py'))
count=0
def check(value,label):
    global count
    assert value,label
    count+=1;print('OK STATIC R10.1:',label)
r=json.loads(read(R/'release.json'));m=json.loads(read(B/'manifest.json'))
check(r['release']=='R10.1' and r['base']=='R10','base/version')
check(m['version']==r['browser']['version']=='0.4.1','browser version')
cs=ET.parse(W/'TaskbarTouch.Agent.csproj').getroot()
check(cs.findtext('./PropertyGroup/Version')==r['windows']['version'],'agent assembly version')
gradle=read(R/'TaskbarTouch-Android/app/build.gradle.kts')
check(f'versionCode = {r["android"]["version_code"]}' in gradle and r['android']['version_name'] in gradle,'Android version')
preserved=json.loads(read(R/'docs/R10.1/coeur-preserve.sha256.json'))['files']
for rel,sha in preserved.items():
    assert hashlib.sha256((R/rel).read_bytes()).hexdigest()==sha,rel
check(len(preserved)>=40,f'{len(preserved)} operational modules identical to R10')
version_files=json.loads(read(R/'docs/R10.1/coeur-preserve.sha256.json'))['version_metadata_files']
for rel,sha in version_files.items():
    old=(R/rel).read_bytes().replace(b'agentVersion = "0.4.1"',b'agentVersion = "0.4.0"').replace(b'version = "0.4.1"',b'version = "0.4.0"').replace(b'release = "R10.1"',b'release = "R10"')
    assert hashlib.sha256(old).hexdigest()==sha,rel
check(len(version_files)==2,'API route implementations unchanged apart from version metadata')
check('PublishSingleFile' in read(W/'TaskbarTouch.Agent.csproj') and r['browser']['development_id']=='ldhocjaoghajoalahkgkbifoheghdnig','single EXE / fixed origin retained')
adapter=read(A/'TaskbarAdapter.kt');gestures=read(A/'KioskTouchGestures.kt');motion=read(A/'UiMotion.kt');main=read(A/'MainActivity.kt');panel=read(A/'InactivityDialog.kt')
check('(convertView?.tag as? Holder)' in adapter and 'if(h.binding==binding)' in adapter,'recycled holder and unchanged binding path')
check('h.iconKey!=ik' in adapter and 'h.targetKey!=tk' in adapter,'icons and targets not systematically rebuilt')
check('ids.getOrPut' in adapter and 'override fun hasStableIds()=true' in adapter,'stable numeric row IDs')
check('prepareReveal' in main and 'prepareReveal' in adapter and 'keys-previousKeys' in adapter,'reveal only new rows on explicit expansion')
check('settleReveals' in main and 'list.animate().alpha' not in main,'no whole-list fade, settle before touch')
check('swipeSurface.translationX = dx' in gestures,'horizontal travel follows finger')
check('R.id.gesture_cleanup' in gestures and 'R.id.swipe_reset' in gestures,'remove old view callbacks during recycling')
check('MotionEvent.ACTION_POINTER_DOWN' in gestures,'cancel multi-touch ambiguity')
check('swipeClose() // Immediate request' in gestures and 'withEndAction' not in gestures,'close dispatch independent from animations')
check('ValueAnimator.areAnimatorsEnabled' in motion and 'reduce_motion' in motion,'system and local reduced motion')
check('DesignTokens.REVEAL_MS' in motion and 'DesignTokens.PANEL_MS' in motion,'shared timing policy')
check('setSheetContent' in panel and 'requestApplyInsets' in panel,'sheet content/insets')
check('dismissImmediately' in panel and 'secondaryPanel?.dismissImmediately()' in main,'lifecycle closes panel without animation wait')
check('closingHandle' in panel and 'body?.translationY' in panel,'panel dragging limited to handle')
style=read(A/'UiStyle.kt');tokens=read(A/'DesignTokens.kt');settings=read(A/'SettingsPanel.kt')
check('val solid:' in style and 'solid_surfaces' in settings,'opaque surface preference')
check('DesignTokens.onAccent' in style and 'DesignTokens.accentText' in style,'text/accent contrast handling')
check('RADIUS_DP = 18f' in tokens,'unified row radius')
check('commandTile' in read(A/'RemotePanel.kt') and 'iconButton' in read(A/'KioskBottomBar.kt'),'shared vector controls')
res=R/'TaskbarTouch-Android/app/src/main/res'
strings={}; ids=set();drawables={p.stem for p in res.rglob('*') if p.is_file() and p.parent.name.startswith('drawable')}
for folder in ('values','values-en'):
    catalog={}
    for p in (res/folder).glob('*.xml'):
        for n in ET.parse(p).getroot():
            if n.tag=='string':
                assert n.get('name') not in catalog,(p,n.get('name'))
                catalog[n.get('name')]=n.text or ''
            if n.tag=='item' and n.get('type')=='id':ids.add(n.get('name'))
    strings[folder]=catalog
for p in A.glob('*.kt'):
    for kind,key in re.findall(r'(?<!android\.)\bR\.(string|drawable|id)\.(\w+)',read(p)):
        assert key in (strings['values'] if kind=='string' else drawables if kind=='drawable' else ids),(p,kind,key)
check(True,'all named Android string/drawable/id references exist')
check(all(k in strings['values-en'] for k in strings['values'] if k.startswith('r101_')),'new texts available FR/EN')
form=read(W/'UI/SettingsForm.cs');visuals=read(W/'UI/AgentVisuals.cs')
check('TabControl' not in form and '_nav' in form and 'ShowPage' in form,'agent sidebar replaces fixed tab strip')
check('GlassCard' in form and 'AgentButton' in form,'agent uses shared themed controls')
check('AgentMonitorMap' in form and 'UpdateScreens(displays)' in form,'real read-only monitor arrangement')
check('SequenceEqual' in read(W/'UI/AgentMonitorMap.cs'),'map does not repaint unchanged snapshots')
check('SyncList' in form and '.Items.Clear()' not in form and 'TopItem' in form,'agent selections and scroll preserved')
check('ShowInTaskbar=true' in form and 'ShowIcon=true' in form and '_brandImage=Icon.ToBitmap' in form,'real brand icon visible')
check('RequestQuit' in form and 'public void RequestQuit()' in read(W/'UI/TrayAgentContext.cs'),'same existing quit path exposed')
check('await Task.Run(BrowserHostRegistration.RepairAutomatic)' in form,'repair scan not run synchronously by button on UI thread')
check('AutoScaleMode.Dpi' in form and 'OnDpiChanged' in form,'DPI resize path')
check('DoubleBuffered=true' in visuals and 'OnDrawColumnHeader' in visuals,'buffered custom controls / themed list headers')
check('SystemInformation.HighContrast' in visuals and 'ShowFocusCues' in visuals,'contrast and keyboard focus paths')
check('appearance-r101.json' in visuals and 'ApplyPalette' in form,'persist local agent appearance')
css=read(B/'popup/popup.css')
check('prefers-color-scheme:light' in css and 'prefers-reduced-motion:reduce' in css,'extension appearance accessibility preferences')
check('forced-colors:active' in css and ':focus-visible' in css,'extension keyboard/high contrast')
check((R/'TaskbarTouch-Android/tests/DesignTokensTest.kt').exists() and (R/'tests/run_gesture_tests.py').exists(),'behavioral test harnesses delivered')
for filename in ['AUDIT-DESIGN.md','SOURCES-EXTERNES.md','RECETTE.md','TESTS.md']:
    assert (R/'docs/R10.1'/filename).exists(),filename
check(True,'audit, research, tests and manual acceptance docs delivered')
print(f'R10.1 STATIC: {count} design guards passed, plus R10/R9.9 guards. No native build or device rendering certified.')
