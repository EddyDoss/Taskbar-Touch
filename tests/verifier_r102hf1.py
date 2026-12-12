#!/usr/bin/env python3
"""HF1 source guards, not a .NET/Android build. Behavioural extension tests are separate."""
from pathlib import Path
import xml.etree.ElementTree as ET
import runpy
R=Path(__file__).resolve().parents[1]
W=R/'TaskbarTouch-Windows-VisualStudio/src/TaskbarTouch.Agent'
A=R/'TaskbarTouch-Android/app/src/main/java/com/taskbartouch/app'
B=R/'TaskbarTouch-Browser'
read=lambda p:p.read_text(encoding='utf-8-sig')
runpy.run_path(str(R/'tests/verifier_r102.py'))
checks=0
def check(ok,msg):
 global checks
 assert ok,msg
 checks+=1;print('HF1 SOURCE:',msg)
project=ET.parse(W/'TaskbarTouch.Agent.csproj').getroot()
removed=[node.get('Remove','').replace('\\','/') for node in project.findall('.//Compile')]
check('Remote/TrayAccess.cs' in removed,'explicit SDK Compile Remove for a leftover TrayAccess.cs')
check(not (W/'Remote/TrayAccess.cs').exists(),'clean distribution contains no retired TrayAccess source')
check(project.findtext('.//UseWindowsForms')=='true' and 'WPF' not in read(W/'TaskbarTouch.Agent.csproj'),'no obsolete UI Automation dependency reintroduced')
p=read(W/'Program.cs');host=read(W/'Browser/NativeHostProcess.cs');mode=read(W/'Core/AgentProcessMode.cs');tray=read(W/'UI/TrayAgentContext.cs');bg=read(B/'src/background.js')
check(p.index('NativeHostProcess.Run')<p.index('new Mutex'),'native mode before interactive singleton')
check('--parent-window=' in mode and 'AgentProcessMode.Invalid' in mode,'unknown/native arguments cannot accidentally start the GUI')
check('AgentProcessMode.QuitRequest' in p and 'EventWaitHandle.OpenExisting' in p,'explicit --quit requests cooperative shutdown')
check('Process.Start' not in host and 'Application.Run' not in host,'native host never launches the agent UI')
check('IsAuthorizedOrigin' in host and 'TellBrowserStopped' in host,'host validates origin and reports loss/absence of agent')
check(tray.index('await _browser.NotifyAgentStoppedAsync()')<tray.index('ExitThread();'),'stop notification precedes pipe teardown')
check('RegisteredWaitHandle' in tray and '_quitWatcher?.Unregister' in tray,'cooperative quit watcher cleaned up')
check('let agentPaused = false' in bg and 'taskbarAgentPaused' in bg,'paused status persisted only for browser session')
check('if (!enabled || agentPaused || nativePort || connecting)' in bg,'paused state guards native spawning')
check('function forceReconnect() {\n  agentPaused = false;' in bg,'explicit reconnect resumes without re-pairing')
check('if (nativePort !== port) return;' in bg,'obsolete port cannot pause current connection')
form=read(W/'UI/SettingsForm.cs');stack=read(W/'UI/AdaptiveStackPanel.cs')
check('AdaptiveStackPanel' in form and 'AutoSizeMode.GrowAndShrink' not in form,'removed width-dependent autosize/card feedback')
check('ColumnCount=4,RowCount=1' in form and 'SizeType.Percent,25' in form,'four equal navigation tabs, no fixed sidebar')
check('Math.Clamp(Left,area.Left' in form and 'OnDpiChanged' in form,'work-area clamp and DPI reflow')
check('TextRenderer.MeasureText' in stack and 'ContentWidth' in stack and 'AutoScrollMinSize' in stack,'content measured to actual width with vertical scrolling')
check('SyncList' in form and 'TopItem' in form and 'TaskbarTouch.ico' in read(W/'TaskbarTouch.Agent.csproj'),'selection, scroll and logo preserved')
bottom=read(A/'KioskBottomBar.kt');sheet=read(A/'InactivityDialog.kt')
check('LayoutParams(style.dp(48f),1)' not in bottom,'old right spacer eliminated')
check('LayoutParams(0,style.dp(44f),1f)' in bottom and 'rightMargin=0' in bottom,'handle takes all width after Start except outer safe padding')
check('Theme_Material_NoActionBar' in sheet and 'MATCH_PARENT' in sheet and 'decorView.setPadding(0,0,0,0)' in sheet,'nonfloating full-height sheet')
check('displayCutout' in sheet and 'systemWindowInsetBottom' in sheet,'system and cutout insets respected')
print(f'HF1: {checks} source checks passed. No native GUI/SDK build implied.')
