# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Projet

Qwix : jeu de dés **Qwixx** multijoueur en ligne (Android, Kotlin, Jetpack Compose, Firebase Auth + Firestore). UI et textes en français. L'architecture reprend celle du projet voisin `../Alpha-FocusParty` (MVVM, singleton `Database`, une factory par ViewModel, navigation par routes string). Le temps réel fonctionne comme le chrono de FocusParty : l'état partagé vit dans Firestore et chaque client l'écoute avec un snapshot listener.

## Workflow après chaque modification demandée

Dès qu'une modification compile (et que les tests passent) :
1. Augmenter la version dans `app/build.gradle.kts` : `versionCode` +1 et `versionName` (+0.1 pour une évolution ou un correctif, ex. `1.1` → `1.2`).
2. Committer avec un message Conventional Commits en français (`feat: …`, `fix: …`, `refactor: …`, `docs: …`).
3. Lancer `./release.sh` : il pousse la branche et publie la GitHub Release avec l'APK (les joueurs reçoivent la mise à jour au lancement). Pour un changement sans effet sur l'app (README, CLAUDE.md…), ne pas changer la version : simplement committer et `git push`.

## Commandes

Windows / Git Bash. Si `java` n'est pas dans le PATH : `export JAVA_HOME="/c/Program Files/Android/Android Studio/jbr"`.

```bash
./gradlew assembleDebug                 # build APK
./gradlew installDebug                  # installer sur l'appareil/émulateur connecté
./gradlew testDebugUnitTest             # tests unitaires JVM (règles du jeu)
./gradlew testDebugUnitTest --tests "com.example.qwix.QwixRulesTest.mapper_roundTrip"   # un seul test
./gradlew lint
```

**Releases** : `./release.sh` (après avoir augmenté `versionCode`/`versionName` dans `app/build.gradle.kts` et committé) teste, construit l'APK signé et crée la GitHub Release `vX.Y` avec l'APK. Au lancement, `utils/UpdateChecker` lit la dernière release via l'API GitHub et propose le téléchargement si elle est plus récente. La signature release vient de `keystore.properties` (non versionné, pointe vers `~/.android/qwix-release.jks`) ; sans ce fichier, le build release retombe sur la clé de debug.

Le build exige `app/google-services.json` (fourni par la console Firebase, package `com.example.qwix`). Sans lui, la tâche `processDebugGoogleServices` échoue.

## Build

- AGP 9 avec **Kotlin intégré** : ne pas ajouter le plugin `org.jetbrains.kotlin.android` (il entre en conflit). Seul `org.jetbrains.kotlin.plugin.compose` est appliqué, et sa version (`kotlin` dans `gradle/libs.versions.toml`) doit rester alignée sur la version de Kotlin embarquée par AGP.
- Toutes les dépendances passent par le version catalog. Compose et Firebase sont versionnés par leurs BOM.

## Architecture

Flux : `view` (Compose) → `viewmodel` → `model/Database` → Firestore, puis Firestore → `callbackFlow` → `StateFlow` → UI.

- **`model/QwixRules.kt`** concentre toute la logique du jeu sous forme de fonctions **pures** `Game -> Game` (`join`, `start`, `roll`, `cross`, `pass`, `leave`), sans dépendance Firebase. Les violations de règle lèvent `GameRuleException`, dont le message est affiché tel quel au joueur. Toute nouvelle règle va ici et se teste dans `QwixRulesTest`.
- **`Database.updateGame(gameId) { rule }`** est le seul chemin d'écriture pendant une partie : une transaction Firestore lit le document, applique la règle pure, puis le réécrit en entier (`tx.set`), ou le supprime si la règle renvoie `null`. Cela garantit la cohérence quand plusieurs joueurs cochent en même temps. Les ViewModels n'écrivent jamais de champs de jeu directement.
- **`model/GameMapper.kt`** gère la conversion `Game` ↔ `Map` pour Firestore (en pur Kotlin, testé par aller-retour). Tout champ ajouté à `Game` doit être ajouté à **la fois** dans `toMap()` et dans `gameFromMap()`. Firestore renvoie les nombres en `Long`.
- **Navigation** : les ViewModels ne reçoivent jamais de `NavController` (ils survivent à la recréation de l'activité et garderaient une référence périmée : les boutons de retour ne marchaient plus). Les composables reçoivent des callbacks (`onBack`, `onOpenGame`…) définis dans `AppNavigation`. L'app est verrouillée en portrait.
- `utils/Session.uid` lit l'utilisateur Firebase courant. Il remplace le `uid` global figé de FocusParty.

### Données Firestore

- `Users/{uid}` : `uid`, `email`, `pseudo`.
- `games/{id}` : un seul document contient tout l'état d'une partie : `status` (WAITING/PLAYING/FINISHED), `players` (ordre de jeu, sans limite de nombre), `playerNames`, `mode` (NORMAL/MIXED_COLORS/MIXED_NUMBERS/MIXED_ALL), `timed`, `highlights` (surbrillance des cases jouables, `true` par défaut), `layout.{red|yellow|green|blue}.{colors,values}` (feuille commune générée à la création), `currentPlayerIndex`, `phase`, `dice`, `deadline`, `colorDeadline`, `whiteDone`, `colorDone`, `pendingColor`, `activeCrossed`, `lockedRows`, `sheets.{uid}.{red|yellow|green|blue}.{crossed,locked}` et `sheets.{uid}.penalties`.
- Les requêtes évitent volontairement les index composites (`whereEqualTo` / `whereArrayContains` seuls, tri côté client).
- Les règles de sécurité sont dans `firestore.rules`. Elles se collent à la main dans la console : il n'y a pas de déploiement via la CLI firebase.

### Déroulement d'un tour (machine à états)

`phase = ROLL` : le joueur actif lance → `phase = DECIDE`. Chaque joueur fait l'étape « somme blanche » (cocher ou passer, puis il est ajouté à `whiteDone`). Le joueur actif fait ensuite l'étape « blanc + couleur » (`colorDone`) ; il peut aussi sauter l'étape blanche en choisissant directement une combinaison couleur. Son choix de phase 2 est stocké dans `pendingColor` et n'est appliqué qu'une fois **tout le monde** sorti de la phase 1 : si 2 lignes sont alors verrouillées (`lockedNow`), la partie s'arrête sans phase 2 ni pénalité ; si le choix n'est plus possible (ligne fermée par un autre), le joueur actif rejoue sa phase 2. La pénalité ne tombe que s'il n'a coché à aucune des deux phases (`activeCrossed`). Ensuite `finishTurn` applique la pénalité éventuelle, verrouille les lignes dont le dernier nombre a été coché (le verrou prend effet au tour suivant ; **règle maison** : tous les joueurs ayant au moins 5 croix dans une ligne qui se ferme reçoivent aussi le cadenas, via `RowState.locked`), vérifie la fin de partie (2 lignes verrouillées ou 4 pénalités), puis passe au joueur suivant. `QwixRules.stepOf` / `allowedCells` dérivent de cet état ce que l'UI affiche et rend cliquable.

Les lignes sont identifiées par la couleur de leur cadenas (`Cell.row`) ; chaque case a sa propre couleur et son nombre dans `SheetLayout`. La somme blanche coche n'importe quelle case portant ce nombre, une combinaison blanc + couleur seulement une case de la couleur du dé. `generateLayout(mode, allowDuplicates)` : sans doublons (modes à couleurs mélangées), chaque couple couleur/nombre n'apparaît qu'une fois sur la feuille.

**Chrono** (optionnel, choisi à la création : champ `timed`, désactivé par défaut ; sans chrono toutes les échéances restent à 0) : le lancer dure `ROLL_MS` = 10 s, chaque phase (étape blanche, étape couleur) `TURN_MS` = 30 s. `deadline` couvre le lancer (phase ROLL) ou l'étape blanche de tous (DECIDE), `colorDeadline` l'étape couleur du joueur actif (démarre quand il a fini l'étape blanche). `QwixRules.applyTimeouts(game, now)` fait expirer les choix (= le joueur ne joue pas ; lancer automatique en ROLL). Il est déclenché par le ticker de `GameViewModel` : à l'échéance pour son propre choix, avec `TIMEOUT_GRACE_MS` de retard pour celui des autres. Les échéances sont en heure locale des appareils (pas d'heure serveur). `Database.updateGame` n'écrit rien si la règle renvoie la partie inchangée.

`MIN_PLAYERS_TO_START = 1` permet de tester seul. Le vrai Qwixx se joue de 2 à 5 joueurs, ici il n'y a pas de maximum.
