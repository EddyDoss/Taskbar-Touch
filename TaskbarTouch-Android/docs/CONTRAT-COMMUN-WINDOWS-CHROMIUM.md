> **R9.9 :** compléments du contrat, session stable et commandes touchTab dans `../../docs/R9.9/CONTRAT_R99.md`. Les routes historiques restent documentées ci-dessous.

# TASKBAR TOUCH — Contrat de compatibilité Android ↔ Agent Windows ↔ Chromium

**À utiliser à l'identique dans les futures archives Windows Forms .NET 8 et extension Manifest V3.**
Le projet Android de cette archive est livré en premier ; les commandes supplémentaires
exigent la version correspondante de l'agent Windows.

## Compatibilité et ports

- Agent **en session utilisateur**, tray Windows, Windows Forms `net8.0-windows` ou `net10.0-windows`, self-contained win-x64.
- HTTPS sur TCP **18766**, certificat autosigné **persistant**. Android épingle son SHA-256 complet.
- Découverte mDNS `_s8pccontrol._tcp.` et annonce UDP 18767 héritées du protocole v1,
  **conservées volontairement** pour compatibilité avec l'agent antérieur.
- Requête UDP `S8PC_DISCOVER_V1|{nonce32hex}`, réponse `S8PC_HERE_V1|{same_nonce}|{pc_name}|18766`.
- `GET /api/v1/info` -> `{ "protocol":1, "name":"PC-ATELIER", "fingerprint":"SHA256_HEX", ... }`.
- `POST /api/v1/pair` -> `{"deviceId":"UUID", "deviceName":"Taskbar Touch · modèle", "pin":"123456"}` -> `{"token":"64hex"}`.
- Requêtes protégées : en-têtes `X-Device-Id`, `X-Device-Token`.
- Première fois : confirmer empreinte PC et code PIN interactif. Reconnexions : aucun nouveau PIN ;
  après DHCP, nouvelle IP acceptée uniquement si **le même certificat** est présenté.
- **Jamais de HTTP clair, jamais de HWND natif non filtré envoyé au téléphone**.

## API de base (compatibles avec l'ancien agent)

- `GET /api/v1/displays` : tableau `[{"id":"\\\\.\\DISPLAY1","label":"Écran 1","primary":true,"x":0,"y":0,"width":1920,"height":1080}]`.
- `GET /api/v1/windows` : tableau `[{"id":"opaque_window_id","title":"Document Word","application":"winword","monitorId":"\\\\.\\DISPLAY2","minimized":false,"foreground":true,"iconPngBase64":"..."}]`.
  `iconPngBase64` est **optionnel**. Conseillé : PNG 48 ou 64px carré, inférieur à 24 KiB, cache par app.
- `POST /api/v1/windows/activate` : `{"windowId":"opaque_window_id"}`.
- `GET /api/v1/status` : `{"online":true, "pc":"PC-ATELIER", "protocol":1}`.

## API Taskbar Touch à AJOUTER dans l'agent suivant

### Déplacement / focus / maximisation Windows

`POST /api/v1/windows/move`
```
{ "windowId":"opaque_window_id", "monitorId":"\\\\.\\DISPLAY3", "maximize":false }
```
Réponse `{"success":true,"message":"Fenêtre déplacée et activée"}` ou réponse d'erreur
`{"success":false,"message":"Windows refuse la prise de focus"}`.
Si `maximize=false`, centrer la fenêtre sur la **zone de travail** du moniteur destination,
conserver sa taille lorsque possible, et contraindre la taille si elle dépasse la zone disponible.
Si elle est maximisée avant l'action, la restaurer pour déplacer puis la réagrandir **uniquement**
si `maximize=true`. Respecter les DPI mixtes, les écrans portrait, et coordonnées négatives.

`POST /api/v1/windows/minimize`: `{ "windowId":"opaque_window_id" }`.

### Extension Chrome / Edge optionnelle

L'extension et l'agent (Native Messaging ou canal local contrôlé) exposeront :

- `GET /api/v1/tabs` -> `[{ "id":"opaque_tab_id", "windowId":"opaque_parent_window_id", "application":"chrome", "title":"UPS — Suivi colis", "monitorId":"\\\\.\\DISPLAY2", "faviconPngBase64":"..." }]`.
- `POST /api/v1/tabs/activate` -> `{"tabId":"opaque_tab_id"}`.
- `POST /api/v1/tabs/move` -> `{"tabId":"opaque_tab_id", "monitorId":"\\\\.\\DISPLAY3", "maximize":false}`.

Pour `tabs/move`, **détacher l'onglet en une nouvelle fenêtre** si nécessaire ; ne pas déplacer
les autres onglets de l'utilisateur sans sa demande. La fenêtre native nouvellement créée
est ensuite déplacée par l'agent Windows. Si aucune extension n'est présente, `/api/v1/tabs`
retourne `[]` ou HTTP 404 et l'APK affiche seulement les fenêtres natives.

### Remarques UX et favoris

- Les favoris sont **de session uniquement** et gérés dans l'APK par `TaskWindow.id`.
- Fermer une fenêtre la supprime de la liste et des favoris, sans élément fantôme.
- Les IDs doivent rester stables durant la vie de la fenêtre, mais peuvent changer après redémarrage.
- L'agent n'a pas à enregistrer les favoris de session.
- Ne jamais réordonnancer ou déplacer brutalement une liste pendant un geste. Appui sur groupe =
  groupe en tête et ouverture ; les autres groupes peuvent rester ouverts.
- Toutes les infos d'écran sont **détectées**, aucune manipulation de résolution / disposition
  n'est réalisée par l'agent.

## Fonctionnement démo / état réel

Les données de démonstration sont locales au téléphone. Aucune commande Windows ne part en démo.
Sans l'agent correspondant, l'interface reste testable, mais **les déplacements réels des fenêtres
et le traitement des onglets Chrome/Edge ne fonctionneront pas**. Les réponses 404 des routes
supplémentaires indiquent qu'un agent ancien n'a pas encore ces fonctions.
