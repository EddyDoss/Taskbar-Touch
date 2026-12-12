"""Optional CSS review. Requires Playwright + installed Chromium (or TT_CHROMIUM path).
Uses clearly simulated state; does not connect to Chrome Native Messaging or a PC.
Not part of TESTER-SOURCES.cmd, not an Android/WinForms screenshot generator.
"""
from pathlib import Path
import json,re,base64,shutil,os
from playwright.sync_api import sync_playwright
P=Path(__file__).resolve().parents[1]
B=P/'TaskbarTouch-Browser';out=P/'docs/R10.1/preuves'
html=(B/'popup/popup.html').read_text()
html=re.sub(r'<script.*?</script>','',html,flags=re.S)
html=html.replace('<link rel="stylesheet" href="popup.css">','<style>'+(B/'popup/popup.css').read_text()+'</style>')
html=html.replace('../assets/icon-48.png','data:image/png;base64,'+base64.b64encode((B/'assets/icon-48.png').read_bytes()).decode())
results=[]
with sync_playwright() as pw:
    exe=os.environ.get('TT_CHROMIUM') or shutil.which('chromium') or shutil.which('google-chrome')
    browser=pw.chromium.launch(headless=True,**({'executable_path':exe} if exe else {}))
    for lang in ['fr','en']:
        messages=json.loads((B/f'_locales/{lang}/messages.json').read_text())
        for scheme in ['dark','light']:
            page=browser.new_page(viewport={'width':360,'height':600},device_scale_factor=1,color_scheme=scheme)
            page.set_content(html)
            page.evaluate('''m=>{document.querySelectorAll('[data-i18n]').forEach(e=>e.textContent=m[e.dataset.i18n]?.message||e.dataset.i18n);
            document.querySelector('#status').textContent=m.connected.message;
            document.querySelector('#tabs').textContent='22';document.querySelector('#windows').textContent='3';
            document.querySelector('#dot').classList.add('online');document.querySelector('#extension-id').textContent='ldhocjaoghajoalahkgkbifoheghdnig';}''',messages)
            state=page.evaluate('''()=>({width:innerWidth,scrollWidth:document.documentElement.scrollWidth,height:document.body.scrollHeight,reconnect:document.querySelector('#reconnect').getBoundingClientRect().toJSON()})''')
            assert state['scrollWidth']<=360,state
            page.screenshot(path=str(out/f'extension-{lang}-{scheme}-fixture.png'),full_page=True)
            page.locator('details').evaluate('(e)=>e.open=true')
            page.locator('#details').evaluate("e=>e.textContent='Native Messaging: this deliberately long diagnostic message must wrap instead of overflowing the popup width.'")
            overflow=page.evaluate('()=>document.documentElement.scrollWidth')
            assert overflow<=360,overflow
            page.emulate_media(reduced_motion='reduce')
            transitions=page.locator('#reconnect').evaluate('(e)=>getComputedStyle(e).transitionDuration')
            assert transitions=='0s',transitions
            results.append({'locale':lang,'theme':scheme,'noHorizontalOverflow':True,'longDiagnosticWraps':True,'reducedMotion':transitions,'simulatedState':True})
            page.close()
    browser.close()
(out/'extension-render.json').write_text(json.dumps({'note':'Real popup HTML/CSS in Chromium with mocked labels and connection counts. Not a Native Messaging connection, APK or EXE screenshot.','cases':results},indent=2))
print(json.dumps(results,indent=2))
