#!/usr/bin/env python3
"""Runs pure Kotlin CLI suites. No Android SDK required. NOT an APK build.
Exit 0: all executed suites passed; 1: failure; 2: tool missing (not a pass).
"""
from pathlib import Path
import os
import re
import shutil
import subprocess
import sys
import tempfile

ROOT = Path(__file__).resolve().parents[1]
SOURCE = ROOT / 'TaskbarTouch-Android/app/src/main/java/com/taskbartouch/app'
NAMES = ['AppIdentity','TaskbarActionPolicy','WindowActionPlanner','TaskbarLogic',
         'ScreenTargetLayout','DiscoveryWire','WireProtocol','ConnectionAddress',
         'MonitorMapGeometry','SessionPresence','GroupCloseSafety',
         'R10Policy','BrowserGrouping','GroupBoundaries','TutorialModel','DesignTokens','RowSwipePolicy']

def invoke(args, **kwargs):
    # Kotlin SDK distributes a .bat on Windows; avoid passing it as a PE binary.
    if os.name == 'nt' and str(args[0]).lower().endswith(('.cmd','.bat')):
        args = ['cmd.exe','/d','/s','/c', subprocess.list2cmdline(args)]
    return subprocess.run(args, check=True, **kwargs)

def main():
    kotlinc = shutil.which('kotlinc')
    java = shutil.which('java')
    if not java and os.environ.get('JAVA_HOME'):
        candidate = Path(os.environ['JAVA_HOME'])/'bin/java.exe'
        if candidate.exists(): java = str(candidate)
    if not kotlinc or not java:
        print('NON EXECUTE : kotlinc et Java requis pour les tests JVM. Pas de resultat positif implicite.')
        return 2
    tests = sorted((ROOT/'TaskbarTouch-Android/tests').glob('*.kt'))
    suites = [t for t in tests if re.search(r'\bfun\s+main\s*\(', t.read_text(encoding='utf-8'))]
    if not suites: raise RuntimeError('Aucune suite Kotlin executable trouvee')
    with tempfile.TemporaryDirectory(prefix='taskbartouch-tests-') as temp:
        jar = Path(temp)/'taskbar-tests.jar'
        invoke([kotlinc, *(str(SOURCE/(n+'.kt')) for n in NAMES),
                *(str(t) for t in tests), '-include-runtime','-d',str(jar)], timeout=180)
        for test in suites:
            invoke([java,'-cp',str(jar),'com.taskbartouch.app.'+test.stem+'Kt'], timeout=30)
    print(f'KOTLIN : {len(suites)} suites executees avec succes. Ni APK ni geste tactile reel valides.')
    return 0

if __name__ == '__main__':
    try: sys.exit(main())
    except (subprocess.SubprocessError, OSError, RuntimeError) as exc:
        print('ECHEC :', exc, file=sys.stderr)
        sys.exit(1)
