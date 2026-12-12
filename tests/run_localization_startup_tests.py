#!/usr/bin/env python3
"""Compile and exercise the actual UiText source with resource/context test doubles.
This uses JDK regex. Run check_localization_icu.py separately for Android ICU rules.
"""
from pathlib import Path
import shutil, subprocess, sys, tempfile
from run_logic_tests import invoke
R=Path(__file__).resolve().parents[1]
k=shutil.which('kotlinc'); j=shutil.which('java')
if not k or not j:
    print('NON EXECUTE: Kotlin/Java required.'); sys.exit(2)
try:
    with tempfile.TemporaryDirectory(prefix='tt-localization-') as folder:
        jar=Path(folder)/'tests.jar'
        invoke([k,*map(str,sorted((R/'tests/localization-harness').glob('*.kt'))),
                str(R/'TaskbarTouch-Android/app/src/main/java/com/taskbartouch/app/UiText.kt'),
                '-include-runtime','-d',str(jar)],timeout=120)
        invoke([j,'-jar',str(jar),str(R/'TaskbarTouch-Android/app/src/main/res')],timeout=30)
except (subprocess.SubprocessError,OSError): sys.exit(1)
