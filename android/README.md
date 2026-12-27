# PR WORK AUTOMATION — application Android (APK)

Wrapper WebView qui embarque l'interface PR WORK et un **navigateur intégré** (aucune sortie vers Chrome).
L'interface web est exportée statiquement dans `app/src/main/assets/www` et servie depuis
`https://appassets.androidplatform.net/index.html`.

## Ce que fait l'APK

| Action dans l'application | Navigateur intégré |
| --- | --- |
| Recherche Google / bouton « Ouvrir » du bloc « Navigateur intégré » | `https://www.google.com/webhp?hl=fr&gl=fr` (ou la recherche `google.com/search?q=…`) |
| Barre d'adresse du navigateur | adresse ou domaine → navigation directe ; texte → recherche Google |
| Bouton « Google » de la barre d'outils | retour à l'accueil Google (dans l'APK) |
| Clic sur « 1. Connecter PR.SOCIAL » | `https://pr.social/login?lang=fr` |
| Clic sur « 2. Connecter INSTAGRAM » | `https://www.instagram.com/accounts/login/` |
| Connexion réussie détectée | `setPrConnected(true)` / `setIgConnected(true)` puis retour à l'app |
| Clic sur « Démarrer le bot » | `toggleBot(true)` → `https://pr.social/tasks` → filtre **Instagram** → ouvre la **première tâche Instagram** |
| Clic sur « Arrêter le bot » | `toggleBot(false)` → fermeture du navigateur intégré, statut `paused`, journal « Bot arrêté » |

Le navigateur intégré est un vrai navigateur dans l'APK : barre d'adresse éditable, bouton retour
(`←`), bouton « Google », barre de progression et fermeture (`✕`). Tous les liens restent dans
l'application (aucune redirection vers Chrome ou une autre app). En mode navigateur libre, le bot
en cours est mis en pause automatiquement.

Détection de connexion :

- PR.SOCIAL : redirection hors de `/login`, `/register`, `/reset`, `/recovery`, `/verify` (l'app redirige vers `/dashboard`).
- Instagram : cookie de session `sessionid` présent et page hors `/accounts/login`, `/challenge`, etc.

Si PR.SOCIAL demande de se connecter sur `/tasks`, le bot se met en pause, la connexion se fait
dans le navigateur intégré, puis le bot reprend automatiquement quand `/dashboard` se charge.

## Passerelle JavaScript

`window.AndroidBridge` (injectée dans la WebView de l'app) :

```kotlin
openLogin(site: String)     // "pr" → pr.social/login, "ig" → instagram.com/accounts/login
toggleBot(running: Boolean) // true → pr.social/tasks puis première tâche Instagram ; false → arrêt
openBrowser(url: String?)   // navigateur libre : URL, domaine ou recherche Google (Google par défaut)
closeBrowser()
```

Les alias `"prsocial"` et `"instagram"` restent acceptés pour `openLogin`.

Fonctions que l'APK appelle dans la page (seule source de vérité de l'interface) :

```kotlin
window.setPrConnected(true)          // badge PR.SOCIAL → « Connecté »
window.setIgConnected(true)          // badge INSTAGRAM → « Connecté »
window.updateTaskCount(n)            // compteur « Tâches terminées »
window.updateBotLog("texte")         // ajout d'une ligne au journal en direct
window.updateBotStatus("running")    // statut du bot : idle | running | paused
```

L'interface n'a ni compteur automatique, ni journal simulé, ni formulaire de connexion factice :
sans ces appels, les badges restent « Non connecté », le compteur reste à 0 et le journal reste vide.

`window.PRBot.message(payload)` est exposée uniquement à la WebView du navigateur intégré pour
remonter la progression (`tasks-ready`, `login-required`, `instagram-selected`, `task-found::…`,
`task-opened::…`, `instagram-not-linked`, `no-instagram-task`, `task-open-failed`).

## Reconstruire le contenu web embarqué

Le site statique vient de l'export Next.js à la racine du dépôt :

```bash
NEXT_EXPORT=1 NEXT_PUBLIC_STATIC_EXPORT=1 pnpm exec next build
rsync -a --delete out/ android/app/src/main/assets/www/
```

Pour charger l'app depuis Vercel au lieu des fichiers embarqués, remplacer `APP_ENTRY` dans
`MainActivity.kt` par l'URL de production (les appels `window.AndroidBridge` restent identiques).

## Compiler l'APK

Avec Android Studio : ouvrir le dossier `android/` puis *Build → Build Bundle(s) / APK(s) → Build APK(s)*.

En ligne de commande (JDK 17 + Android SDK 35) :

```bash
cd android
./gradlew assembleDebug      # APK de test, signé avec la clé debug
./gradlew assembleRelease    # APK release (à signer avant diffusion)
```

Sortie : `android/app/build/outputs/apk/debug/app-debug.apk`.

## Notes

- `targetSdk = 34`, `minSdk = 24`, seule permission : `INTERNET`.
- Cookies et `localStorage` persistent entre les sessions (la connexion PR.SOCIAL / Instagram reste active).
- La WebView du navigateur ignore les liens profonds (`instagram://`, `intent://`) pour rester dans l'APK.
- Le navigateur utilise un User-Agent Chrome mobile (sans le marqueur `wv`) pour que Google ne bloque
  pas la recherche / connexion dans la WebView.
- En aperçu web (hors APK), les boutons « Connecter », « Démarrer / Arrêter le bot » ne font rien
  d'autre qu'appeler `window.AndroidBridge` : sans APK, les badges restent « Non connecté », le
  compteur reste à 0 et le journal reste vide (aucune simulation).
- En aperçu web (hors APK), le bloc « Navigateur intégré » ouvre une feuille de navigation dans la page ;
  dans l'APK, c'est le navigateur natif intégré qui s'ouvre et tous les sites s'affichent normalement.
