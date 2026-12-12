# CONTRAT GELÉ : Taskbar Touch Browser Bridge v1 (Chrome + Edge)

**Document de préparation de la 3e archive : l'extension non empaquetée ne fait PAS partie de ce ZIP.**

## Installation / permissions

- Extension **Manifest V3** avec `nativeMessaging`, `tabs` et `windows`.
- Hôte enregistré : **`com.taskbartouch.bridge`**, sous `HKCU\Software\Google\Chrome\NativeMessagingHosts` et `HKCU\Software\Microsoft\Edge\NativeMessagingHosts`.
- Un ID Chrome et/ou Edge **réel** saisi par l'utilisateur dans le tray sera inscrit dans `allowed_origins`.
- `chrome.runtime.connectNative('com.taskbartouch.bridge')` doit ouvrir un canal **persistant**.
- Reconnaître `port.onDisconnect`, effectuer une nouvelle tentative avec backoff. Pas d'accès au serveur HTTPS depuis l'extension : toutes les communications sont locales via Native Messaging.
- L'agent est démarré en session utilisateur avant la connexion ; sinon le host natif sort sans action.

## Protocole Browser ↔ agent

Framing : standard Native Messaging : préfixe 4 octets little-endian avec taille des **octets UTF-8 JSON**, maximum **1 Mio par message** de l'hôte. Le même framing est utilisé dans le named pipe `TaskbarTouch_BrowserBridge_V1`. Le host secondaire exécute `TaskbarTouch.Agent.exe --native-host`, ou est lancé directement par Chrome avec `chrome-extension://<id>/`. Le tray garde une connexion locale par instance extension/profil.

Extension => agent :

```json
{"type":"hello","browser":"chrome"}
```

Agent => extension :

```json
{"type":"hello","protocol":1,"agent":"Taskbar Touch"}
```

L'extension émet un snapshot complet (debounce 100-250ms) après démarrage ou événements `tabs`/`windows`. Les IDs de fenêtres et d'onglets sont ceux de l'API Chromium, **ils ne sont jamais directement envoyés à Android**.

```json
{
  "type":"snapshot", "browser":"chrome",
  "windows":[
    {"id": 101, "left":1920,"top":0,"width":1200,"height":800,"focused":true,
     "tabs":[
       {"id":201,"title":"UPS — Suivi colis","active":true,"faviconPngBase64":null},
       {"id":202,"title":"Extranet SAV","active":false,"faviconPngBase64":null}
     ]}
  ]
}
```

`browser` prend `chrome` ou `edge` (ou `msedge`). L'agent renvoie dans `/api/v1/tabs` un ID opaque stable tant que l'onglet et le port d'extension restent connectés. `application` vaut `chrome` ou `msedge`. `windowId` vaut un identifiant parent opaque `bw_...`, aussi utilisable par `/api/v1/windows/minimize`.

## Commandes agent => extension

La future extension doit gérer **ces messages et exactement ces propriétés**. L'agent ajoute un identifiant de requête `requestId` et attend une réponse au plus 8 secondes.

```json
{"type":"activateTab","requestId":"aabbcc...","tabId":201,"windowId":101}
```

Effet : `chrome.tabs.update(tabId, {active:true})`, puis `chrome.windows.update(windowId, {focused:true})`. L'onglet reste à sa place.

```json
{"type":"moveTab","requestId":"aabbcc...","tabId":201,"windowId":101,"monitor":{"x":1920,"y":0,"width":1200,"height":1040},"maximize":false}
```

Effet : **détacher uniquement cet onglet** (ex : `chrome.windows.create({tabId, type:'normal', left, top, width, height, focused:true})`). Dimensions/position centrées sur le moniteur transmis par l'agent, qui connaît la configuration réelle de Windows. Ne pas déplacer tous les autres onglets. `maximize=true` => après création, mettre la nouvelle fenêtre maximisée avec `chrome.windows.update` si possible.

```json
{"type":"minimizeWindow","requestId":"aabbcc...","windowId":101}
```

Effet : `chrome.windows.update(windowId, {state:'minimized'})`.

Réponse extension => agent à chaque commande :

```json
{"type":"result","requestId":"aabbcc...","success":true,"message":"Onglet activé"}
```

En cas d'échec : `success:false` et `message` explicite (fenêtre disparue, permissions insuffisantes). L'extension publie ensuite un nouveau snapshot afin de mettre les positions à jour.

## Points de test indispensables pour la 3e archive

- Deux navigateurs Chrome/Edge connectés simultanément (IDs non confondus).
- Plusieurs fenêtres Chrome et plusieurs profils, titres modifiés et onglets fermés.
- Déplacement d'un seul onglet vers écran portrait + coordonnées négatives.
- Pas de duplication visible côté Android entre fenêtre navigateur parente et ses onglets.
- Reconnexion automatique de `connectNative` après redémarrage agent ou navigateur.
- Aucun contenu de pages web, aucun historique ni URL sensible requis dans les snapshots : seul **titre et favicon optionnel**.
- Vérifier la compatibilité de `faviconPngBase64` limité à 35 000 caractères.
