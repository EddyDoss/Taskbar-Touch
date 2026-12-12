#!/usr/bin/env python3
"""Audit hors ligne du contrat Taskbar Touch. Ne remplace PAS les compilations."""
from pathlib import Path
import json
import re
import sys
import xml.etree.ElementTree as ET

BASE = Path(__file__).resolve().parents[1]
ANDROID = BASE / 'TaskbarTouch-Android'
WIN = BASE / 'TaskbarTouch-Windows-VisualStudio'
BROWSER = BASE / 'TaskbarTouch-Browser'

def check(ok, description):
    print(('OK   ' if ok else 'ECHEC') + ' | ' + description)
    if not ok:
        raise AssertionError(description)

def read(path):
    return path.read_text(encoding='utf-8-sig')

release = json.loads(read(BASE / 'release.json'))
manifest = json.loads(read(BROWSER / 'manifest.json'))
check(manifest['manifest_version'] == 3, 'Extension Chromium Manifest V3')
check(all(x in manifest['permissions'] for x in ('tabs', 'nativeMessaging')), 'Permissions minimales extension')
check(manifest['background']['type'] == 'module', 'Service worker JavaScript module')
check(manifest['version'] == release['browser']['version'], 'Version extension égale à release.json')

xml = ET.parse(ANDROID / 'app/src/main/AndroidManifest.xml').getroot()
perms = {p.attrib.get('{http://schemas.android.com/apk/res/android}name') for p in xml.findall('uses-permission')}
check('android.permission.INTERNET' in perms, 'Accès réseau Android')
check('android.permission.READ_SMS' not in perms, 'Absence de permission Android intrusive')
android_build = read(ANDROID / 'app/build.gradle.kts')
check('compileSdk = 36' in android_build and 'targetSdk = 36' in android_build and 'minSdk = 26' in android_build, 'API Android 36 et compatibilité Android 8+')
check('versionName = "'+release['android']['version_name']+'"' in android_build, 'Version Android égale à release.json')
check('versionCode = '+str(release['android']['version_code']) in android_build, 'Code de mise à jour Android cohérent')
csproj = ET.parse(WIN / 'src/TaskbarTouch.Agent/TaskbarTouch.Agent.csproj').getroot()
check(csproj.findtext('.//TargetFramework') == 'net8.0-windows', 'Agent WinForms .NET 8')
check(csproj.findtext('.//UseWindowsForms') == 'true', 'Agent utilise Windows Forms')
check(csproj.findtext('.//Version') == release['windows']['version'], 'Version agent égale à release.json')
check((WIN / 'TaskbarTouch.sln').is_file(), 'Solution Visual Studio incluse')

wire = read(ANDROID / 'app/src/main/java/com/taskbartouch/app/WireProtocol.kt')
server = read(WIN / 'src/TaskbarTouch.Agent/Network/ApiServer.cs') + read(WIN / 'src/TaskbarTouch.Agent/Network/ApiServer.R10.cs')
http = read(ANDROID / 'app/src/main/java/com/taskbartouch/app/NetworkClient.kt')
check('18766' in wire and '18766' in server, 'Port HTTPS commun 18766')
check('_s8pccontrol._tcp.' in wire and '_s8pccontrol._tcp.local' in read(WIN / 'src/TaskbarTouch.Agent/Network/MdnsResponder.cs'), 'Service mDNS commun')
check('S8PC_DISCOVER_V1' in read(ANDROID / 'app/src/main/java/com/taskbartouch/app/DiscoveryWire.kt') and
      'S8PC_DISCOVER_V1' in read(WIN / 'src/TaskbarTouch.Agent/Network/UdpDiscoveryServer.cs'), 'Annonce UDP compatible')
check('X-Device-Token' in http and 'X-Device-Token' in server, 'Authentification client commune')
check('pinnedContext' in http and 'CertificateIdentity' in read(WIN / 'src/TaskbarTouch.Agent/UI/TrayAgentContext.cs'), 'Certificat épinglé et identité Windows')
android_routes = set(re.findall(r'"(/api/v1/[^"\n]+)"', http))
android_routes.discard('/api/v1/$endpoint')
for literal_set in re.findall(r'require\(endpoint in setOf\(([^)]+)\)\)', http):
    android_routes.update('/api/v1/'+p for p in re.findall(r'"([^"]+)"', literal_set))
server_routes = set(re.findall(r'web\.Map(?:Get|Post|Delete)\("(/api/v1/[^"\n]+)"', server))
normalized = lambda r: re.sub(r'\$\{?[^}/]+\}?', '{dynamic}', r)
check(all((route in server_routes or
           (route.startswith('/api/v1/files/outbox/') and '/api/v1/files/outbox/{filename}' in server_routes) or
           (route.startswith('/api/v1/windows/favorites/') and '/api/v1/windows/favorites/{id}' in server_routes))
          for route in android_routes), 'Routes Android présentes dans l’agent Windows')
print(f'Routes Android utilisées: {len(android_routes)} / Routes déclarées agent: {len(server_routes)}')

client = read(ANDROID / 'app/src/main/java/com/taskbartouch/app/MainActivity.kt')
winhub = read(WIN / 'src/TaskbarTouch.Agent/Browser/BrowserBridgeHub.cs')
extcode = read(BROWSER / 'src/protocol.mjs') + read(BROWSER / 'src/background.js')
registration = read(WIN / 'src/TaskbarTouch.Agent/Browser/BrowserHostRegistration.cs')
check('com.taskbartouch.bridge' in registration and 'com.taskbartouch.bridge' in extcode, 'Nom Native Messaging unique')
check('BrowserPipeName.Value' in winhub and 'TaskbarTouch_BrowserBridge_V1' in read(WIN / 'src/TaskbarTouch.Agent/Browser/BrowserPipeName.cs') and 'TaskbarTouch_BrowserBridge_V1' in read(BROWSER / 'docs/CONTRAT-AGENT-V1.md'), 'Nom du canal natif documenté et partagé')
check(all(f'"{cmd}"' in winhub and f"'{cmd}'" in extcode for cmd in ('activateTab','moveTab','minimizeWindow','closeTab','toggleMaximizeWindow','touchTab')), 'Commandes Chromium cohérentes')
check('NetworkClient.touchWindow' in client and 'R10Policy.destination' in client and
      '/api/v1/windows/touch' in server and '/api/v1/tabs/touch' in server,
      'Actions tactiles vers le favori ; état relu côté PC au moment du toucher')
check('/api/v1/state' in server and '/api/v1/state' in http, 'Instantané groupé agent/Android')
check('pinned' in read(ANDROID / 'app/src/main/java/com/taskbartouch/app/TaskbarLogic.kt'), 'Favoris de session prévus')
print('\nAUDIT STATIQUE INTER-PROJETS : OK (compilation native et tests matériels restent nécessaires)')
