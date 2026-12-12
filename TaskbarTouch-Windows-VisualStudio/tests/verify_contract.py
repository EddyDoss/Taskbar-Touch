#!/usr/bin/env python3
"""Offline static checks (not a replacement for `dotnet build` on Windows)."""
from pathlib import Path
import re,sys,xml.etree.ElementTree as ET,zipfile
root=Path(__file__).resolve().parents[1]
src=root/'src'/'TaskbarTouch.Agent'
api=(src/'Network'/'ApiServer.cs').read_text(encoding='utf8')+(src/'Network'/'ApiServer.R10.cs').read_text(encoding='utf8')
urls=set(re.findall(r'web\.Map(?:Get|Post|Delete)\("([^" ]+)',api))
required={
'/api/v1/info','/api/v1/pair','/api/v1/status','/api/v1/displays','/api/v1/windows',
'/api/v1/windows/activate','/api/v1/windows/move','/api/v1/windows/minimize',
'/api/v1/windows/favorites','/api/v1/tabs','/api/v1/tabs/activate','/api/v1/tabs/move',
'/api/v1/tiles','/api/v1/action','/api/v1/clipboard','/api/v1/text','/api/v1/mouse',
'/api/v1/files/upload','/api/v1/files/outbox','/api/v1/files/outbox/{filename}'
}
missing=required-urls
assert not missing,f'API route(s) missing: {missing}'
csproj=ET.parse(src/'TaskbarTouch.Agent.csproj').getroot()
values={n.tag:n.text for n in csproj.iter() if n.text}
assert values['TargetFramework']=='net8.0-windows'
assert values['UseWindowsForms']=='true'
assert 'NativeMessagingHosts' in (src/'Browser'/'BrowserHostRegistration.cs').read_text()
assert 'TaskbarTouch_BrowserBridge_V1' in (src/'Browser'/'BrowserPipeName.cs').read_text()
assert (src/'Assets'/'TaskbarTouch.ico').stat().st_size>1000
assert (root/'TaskbarTouch.sln').exists()
for ext in ('PUBLIER-EXE-PORTABLE.cmd','scripts/PUBLIER-EXE-PORTABLE.ps1'):
 assert (root/ext).exists(),ext
assert len(list(src.rglob('*.cs')))>=15
print('PASS static: .NET 8 WinForms project; 20+ routes; browser bridge; resources, solution and scripts')
print('API route paths:',len(urls),' / Source .cs files:',len(list(src.rglob('*.cs'))))
