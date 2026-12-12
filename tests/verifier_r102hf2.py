#!/usr/bin/env python3
"""HF2 source checks, NOT a C# compiler and NOT a PowerShell runtime test."""
from pathlib import Path
import json, re, runpy, xml.etree.ElementTree as ET
R=Path(__file__).resolve().parents[1]
W=R/'TaskbarTouch-Windows-VisualStudio'
S=W/'src/TaskbarTouch.Agent'
runpy.run_path(str(R/'tests/verifier_r102hf1.py'))

def code_only(source):
    # Limited lexical removal for a source contract check, NOT a C# parser/compiler.
    literals = r'//[^\n]*|/\*[\s\S]*?\*/|@"(?:""|[^"])*"|"(?:\\.|[^"\\])*"|\'(?:\\.|[^\'\\])*\''
    return re.sub(literals, lambda m: ' ' * len(m.group()), source)

def class_map(sources):
    result={}
    for path,body in sources.items():
        code=code_only(body)
        for m in re.finditer(r'\b(?:(internal|public|private|protected)\s+)?(?:(sealed)\s+)?class\s+(\w+)\s*(?::\s*([\w.]+))?',code):
            visibility,sealed,name,parent=m.groups()
            # Only project-level UI classes matter here (nested helper names can repeat).
            if name in ('GlassCard','StackCard') and name in result:
                raise AssertionError(f'duplicate {name}: {path}')
            result[name]=(bool(sealed),parent,path)
    return result

def assert_glass_contract(sources):
    classes=class_map(sources)
    assert 'GlassCard' in classes and 'StackCard' in classes
    assert classes['GlassCard'][:2]==(False,'Panel'),'GlassCard must inherit Panel and MUST NOT be sealed'
    assert classes['StackCard'][1]=='GlassCard','StackCard must keep real Panel ancestry'
    for name,(sealed,parent,path) in classes.items():
        if parent in classes:
            assert not classes[parent][0],f'{name} derives from sealed project class {parent} in {path}'

ui={str(p):p.read_text(encoding='utf-8-sig') for p in (S/'UI').glob('*.cs')}
assert_glass_contract(ui)
print('HF2 STATIC: UI class graph has no inheritance from a sealed project class')
# Negative case reproduces the source combination named by the log, not a native compilation.
v=str(S/'UI/AgentVisuals.cs')
bad=dict(ui);bad[v]=bad[v].replace('internal class GlassCard : Panel','internal sealed class GlassCard : Panel',1)
try:
    assert_glass_contract(bad)
except AssertionError: pass
else: raise AssertionError('The regression check missed sealed GlassCard')
print('HF2 NEGATIVE: sealed GlassCard rejected by source contract')
pat=r'(?m)^(?P<indent>\s*)internal\s+(?:sealed\s+)?class\s+GlassCard\s*:\s*Panel\b'
repair=lambda s:re.sub(pat,lambda m:m['indent']+'internal class GlassCard : Panel',s)
fixed=repair(bad[v]);assert fixed==ui[v];assert repair(fixed)==fixed
assert 'internal sealed class AgentPalette' in fixed
assert 'internal sealed class AgentButton' in fixed
print('HF2 STATIC: precise source substitution is idempotent; unrelated sealed classes preserved')
project=ET.parse(S/'TaskbarTouch.Agent.csproj').getroot()
assert any(x.get('Remove')==r'Remote\TrayAccess.cs' for x in project.findall('./ItemGroup/Compile'))
g=project.find('./Target[@Name="TaskbarTouchRetiredTrayGuardHF2"]')
assert g is not None and g.get('BeforeTargets')=='CoreCompile'
i=g.find('./ItemGroup/Compile');assert i.get('Remove')=='@(Compile)'
assert i.get('Condition')=="'%(Compile.Filename)%(Compile.Extension)' == 'TrayAccess.cs'"
assert not (S/'Remote/TrayAccess.cs').exists()
assert not any('System.Windows.Automation' in p.read_text() for p in S.rglob('*.cs'))
print('HF2 STATIC: early and pre-CoreCompile exclusions; no retired UI Automation source shipped')
ps=(W/'REPARER-COMPILATION-WINDOWS-HF2.ps1').read_text(encoding='utf-8-sig')
for text in ('-getItem:Compile','-target:TaskbarTouchRetiredTrayGuardHF2','TaskbarTouch-Build-Backups',
             'AgentVisuals.cs.bak','TrayAccess.cs.retired','[CIBLE]','[IO.File]::Delete($retired)',
             'HF2-COMPILATION-WINDOWS.log','Assert-Hf2Sources','-notin @(\'0.4.2\',\'0.4.2.1\')'):
    assert text in ps,text
assert ps.index("'TrayAccess.cs.retired')) }") < ps.index('[IO.File]::Delete($retired)')
assert 'Stop-Process' not in ps and 'taskkill' not in ps and 'Remove-Item' not in ps
pub=(W/'scripts/PUBLIER-EXE-PORTABLE.ps1').read_text(encoding='utf-8-sig')
assert pub.index('-CheckOnly -VerifyCompileInputs') < pub.index('& dotnet restore')
assert (W/'CORRIGER-WINDOWS-HF2.cmd').exists()
print('HF2 STATIC: repair backup/check/log paths and publisher preflight wired')
r=json.loads((R/'release.json').read_text());assert r['release']=='R10.2-HF2'
assert r['windows']['version']==r['browser']['version']=='0.4.2.1'
assert r['android']['version_name']=='0.4.2-r10.2-hf1'
print('HF2 STATIC: functional versions preserved; only compilation/package hotfix')
print('NOT RUN here: MSBuild, C# compilation, PowerShell execution, Windows UI.')
