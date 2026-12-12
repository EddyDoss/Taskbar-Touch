#!/usr/bin/env python3
"""Vérifie seulement la couverture DOCUMENTAIRE de notre revue UX, pas les binaires."""
import json
from pathlib import Path

root=Path(__file__).resolve().parents[1]
checks = [
 'docs/00_LIRE_EN_PREMIER.md',
 'docs/UX/CONTRAT_UX_V1.md',
 'docs/UX/GESTES_ET_DYNAMIQUE.md',
 'docs/UX/PREMIERE_CONNEXION.md',
 'docs/UX/PARAMETRES_ET_AGENT.md',
 'docs/UX/CHROMIUM_ET_FENETRES.md',
 'docs/REVUE_CONTRAT_VS_CODE.md',
 'docs/RECETTE/TESTS_ACCEPTATION.md',
 'docs/REGISTRE_EXIGENCES.json',
 'references/visuels/01_kiosque_liste_compacte.png',
 'references/visuels/02_groupe_chrome_liste.png',
 'references/visuels/03_identite_concept_C_planche.png',
 'references/visuels/04_identite_C_variantes.png',
 'references/visuels/README.md',
 'TaskbarTouch-Android/app/src/main/java/com/taskbartouch/app/MainActivity.kt',
 'TaskbarTouch-Windows-VisualStudio/src/TaskbarTouch.Agent/Network/ApiServer.cs',
 'TaskbarTouch-Browser/manifest.json',
]
for file in checks:
 assert (root/file).is_file(), f'Fichier absent: {file}'
reg=json.loads((root/'docs/REGISTRE_EXIGENCES.json').read_text('utf-8'))
ids=[x['id'] for x in reg['exigences']]
assert len(ids)>35 and len(set(ids))==len(ids), 'registre incomplet/doublons'
allowed={'code_non_valide','configuration_non_testee','partiel','absent','defaut_connu'}
for row in reg['exigences']:
 assert row['etat_sources'] in allowed, row
 if row['preuve']: assert (root/row['preuve']).is_file(), 'preuve absente '+row['preuve']
assert all(x in ids for x in ['UX-010','UX-012','UX-014','NET-001','NET-006','CHR-005'])
ux=(root/'docs/UX/CONTRAT_UX_V1.md').read_text('utf-8')
gest=(root/'docs/UX/GESTES_ET_DYNAMIQUE.md').read_text('utf-8')
onb=(root/'docs/UX/PREMIERE_CONNEXION.md').read_text('utf-8')
assert all(s in ux for s in ('miniat', 'favori', 'icône', 'groupe', 'écran'))
assert all(s in gest for s in ('Double', 'Appui long', 'défilement', 'maxim'))
assert all(s in onb for s in ('mDNS', 'UDP', 'PIN', 'empreinte', 'Keystore', 'QR code'))
print(f'OK : {len(checks)} fichiers/références présents et {len(ids)} exigences vérifiées (documentation/traçabilité).')
print('ATTENTION : ce test ne valide PAS la compilation ni le fonctionnement sur Android et Windows.')
