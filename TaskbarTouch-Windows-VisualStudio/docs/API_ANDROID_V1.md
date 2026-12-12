# Contrat APK Android → Agent Windows

Compatible avec **TaskbarTouch-Android-Prototype.zip** (ne pas changer les ports ou les noms de clés).

- HTTPS/TCP `18766`, certificat auto-signé persistant, appairage par empreinte SHA-256 exacte.
- mDNS `_s8pccontrol._tcp.local`, service demandé par Android : `_s8pccontrol._tcp.`.
- UDP/18767 : `S8PC_DISCOVER_V1|<nonce32hex>` -> `S8PC_HERE_V1|<nonce>|<PC>|18766`.
- PIN à 6 chiffres, validité 10 min, puis jeton de 64 caractères hexadécimaux.
- En-têtes d'authentification : `X-Device-Id`, `X-Device-Token`.

## Routes

| Méthode | Chemin | Résultat / champ clés |
|---|---|---|
| GET | `/api/v1/info` | `protocol,name,fingerprint` — public |
| POST | `/api/v1/pair` | `deviceId,deviceName,pin` → `token` — public |
| GET | `/api/v1/status` | `online,pc,protocol` |
| GET | `/api/v1/displays` | `[{id,label,primary,x,y,width,height}]` |
| GET | `/api/v1/windows` | `[{id,title,application,monitorId,minimized,foreground,iconPngBase64,lastActive}]` |
| POST | `/api/v1/windows/activate` | `{windowId}` |
| POST | `/api/v1/windows/move` | `{windowId,monitorId,maximize}` |
| POST | `/api/v1/windows/minimize` | `{windowId}` |
| GET/POST/DELETE | `/api/v1/windows/favorites` | Compatibilité v1 ; favoris Taskbar Touch gérés sur Android |
| GET | `/api/v1/tabs` | `[{id,windowId,title,application,monitorId,faviconPngBase64}]` |
| POST | `/api/v1/tabs/activate` | `{tabId}` |
| POST | `/api/v1/tabs/move` | `{tabId,monitorId,maximize}` |
| GET | `/api/v1/browser/status` | État du bridge Chromium, pour diagnostic |
| GET | `/api/v1/tiles` | `[]` (prototype centré sur taskbar) |
| POST | `/api/v1/action` | Désactivé dans ce prototype |
| GET/POST | `/api/v1/clipboard` | Texte du presse-papiers |
| POST | `/api/v1/text` | Copie un texte dans le presse-papiers ; pas de saisie arbitraire dans une app |
| POST | `/api/v1/mouse` | `{dx,dy,click}` |
| POST | `/api/v1/files/upload` | Octet brut, `X-Filename`, 25 Mo max |
| GET | `/api/v1/files/outbox` | Fichiers accessibles dans le répertoire Outbox |
| GET | `/api/v1/files/outbox/{filename}` | Téléchargement |

`WindowDto.id` est opaque, jamais un handle Win32 direct. `monitorId` utilise le `Screen.DeviceName` du moniteur réel. L'agent ne modifie jamais les résolutions ni la configuration des moniteurs.

## Comportement de l'APK

- L'APK rafraîchit `displays`, `windows` et `tabs` environ toutes les 2,8 s.
- Lorsque des onglets Chrome/Edge sont disponibles, il masque les fenêtres natives parentes du même navigateur pour éviter les doublons. Les onglets portent un `application` égal au processus navigateur (`chrome` / `msedge`).
- Les favoris et groupes sont gérés côté téléphone uniquement, dans la session courante.
- L'envoi d'une fenêtre vers un écran passe par `/windows/move` avec `maximize=false` (toucher simple) ou `true` (double toucher).
- Les boutons 1...N sont générés selon le nombre de moniteurs renvoyés.
