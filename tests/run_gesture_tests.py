#!/usr/bin/env python3
"""Deterministic dispatch tests using the actual recognizer and explicit Android test doubles. Not an APK build."""
from pathlib import Path
import subprocess,sys,shutil,tempfile
from run_logic_tests import invoke
R=Path(__file__).resolve().parents[1]
k=shutil.which('kotlinc');j=shutil.which('java')
if not k or not j: print('NON EXECUTE: Kotlin/Java missing');sys.exit(2)
try:
    with tempfile.TemporaryDirectory(prefix='tt-gestures-') as folder:
        jar=Path(folder)/'tests.jar'
        invoke([k,*map(str,(R/'tests/gesture-harness').glob('*.kt')),str(R/'TaskbarTouch-Android/app/src/main/java/com/taskbartouch/app/KioskTouchGestures.kt'),str(R/'TaskbarTouch-Android/app/src/main/java/com/taskbartouch/app/RowSwipePolicy.kt'),'-include-runtime','-d',str(jar)],timeout=180)
        invoke([j,'-jar',str(jar)],timeout=30)
except (subprocess.SubprocessError,OSError):sys.exit(1)
