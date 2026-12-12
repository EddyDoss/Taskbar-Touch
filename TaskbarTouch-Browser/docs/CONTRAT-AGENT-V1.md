> **R9.9 :** compléments du contrat, session stable et commandes touchTab dans `../../docs/R9.9/CONTRAT_R99.md`. Les routes historiques restent documentées ci-dessous.

# Protocole natif Taskbar Touch, version 1 — figé

Compatible avec `TaskbarTouch-Windows-VisualStudio/src/TaskbarTouch.Agent/Browser`.

| Dimension | Valeur attendue |
|---|---|
| Hôte Native Messaging | `com.taskbartouch.bridge` |
| Pipe local agent | `TaskbarTouch_BrowserBridge_V1` |
| Commandes | `activateTab`, `moveTab`, `minimizeWindow` |
| État | `hello`, `snapshot`, `result` |
| Transport | `chrome.runtime.connectNative` (stdin/stdout UTF-8 length-prefix) |
| Agent réseau Android | HTTPS TCP 18766, aucun nouvel endpoint nécessaire |
| Trame limitée par agent | 1 000 000 octets, extension limite à 800 000 octets |

## Extension vers agent

```json
{"type":"hello","browser":"chrome"}
```

Puis :

```json
{"type":"snapshot","browser":"edge","windows":[{"id":101,"left":-1200,"top":0,"width":1200,"height":1900,"focused":true,"tabs":[{"id":201,"title":"UPS — Suivi colis","active":true,"faviconPngBase64":null}]}]}
```

Le navigateur est `chrome` ou `edge`. Aucun URL d'onglet n'est transmis.

## Agent vers extension

```json
{"type":"activateTab","requestId":"abc-123","tabId":201,"windowId":101}
```
```json
{"type":"moveTab","requestId":"abc-124","tabId":201,"windowId":101,"monitor":{"x":1920,"y":0,"width":1200,"height":1040},"maximize":false}
```
```json
{"type":"minimizeWindow","requestId":"abc-125","windowId":101}
```

Réponse pour toute commande :

```json
{"type":"result","requestId":"abc-124","success":true,"message":"Onglet déplacé vers l’écran"}
```

La gestion des moniteurs reste entièrement du ressort de l'agent Windows. Le smartphone peut changer le moniteur cible en un seul toucher. L'extension ne détecte et ne configure aucun moniteur.

## Limites à prendre en compte

- Un onglet Chrome n'est pas une fenêtre Windows : `moveTab` crée une nouvelle fenêtre
  **seulement si l'onglet n'est pas déjà sur le moniteur visé**. Sinon il active
  la fenêtre actuelle, ou la maximise si demandé, sans détacher l'onglet.
- Le programme Windows détermine les écrans disponibles, puis transmet la zone de travail du moniteur.
- Des onglets spéciaux (`chrome://`, `edge://`) peuvent ne pas avoir d'icône ou être restreints.
- Les favicons manquantes sont remplacées côté Android par des icônes génériques.
- Le popup montre l'ID réel de chaque installation non empaquetée. Enregistrer chaque ID dans les champs Chrome/Edge du tray.
